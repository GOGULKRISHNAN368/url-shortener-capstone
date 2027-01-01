package com.gogul.urlshortener.controller;

import java.net.URI;

import com.gogul.urlshortener.exception.InvalidStoredDestinationException;
import com.gogul.urlshortener.exception.RedirectOverloadException;
import com.gogul.urlshortener.analytics.ClickEventMetadataExtractor;
import com.gogul.urlshortener.analytics.ClickEventProducer;
import com.gogul.urlshortener.service.RedirectMetrics;
import com.gogul.urlshortener.service.RedirectRateLimiter;
import com.gogul.urlshortener.service.RedirectService;
import com.gogul.urlshortener.service.ShortCodeValidator;
import jakarta.servlet.http.HttpServletRequest;
import io.micrometer.core.instrument.Timer;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RequestMethod;

@RestController
public class PublicRedirectController {

    private final RedirectService redirectService;
    private final ShortCodeValidator shortCodeValidator;
    private final RedirectRateLimiter rateLimiter;
    private final RedirectMetrics metrics;
    private final ClickEventMetadataExtractor clickEventMetadataExtractor;
    private final ClickEventProducer clickEventProducer;

    public PublicRedirectController(
            RedirectService redirectService,
            ShortCodeValidator shortCodeValidator,
            RedirectRateLimiter rateLimiter,
            RedirectMetrics metrics,
            ClickEventMetadataExtractor clickEventMetadataExtractor,
            ClickEventProducer clickEventProducer) {
        this.redirectService = redirectService;
        this.shortCodeValidator = shortCodeValidator;
        this.rateLimiter = rateLimiter;
        this.metrics = metrics;
        this.clickEventMetadataExtractor = clickEventMetadataExtractor;
        this.clickEventProducer = clickEventProducer;
    }

    @RequestMapping(path = {"/{shortCode}", "/r/{shortCode}"}, method = {RequestMethod.GET, RequestMethod.HEAD})
    public ResponseEntity<Void> redirect(
            @PathVariable String shortCode,
            HttpServletRequest request) {
        Timer.Sample timer = metrics.startRedirectTimer();
        try {
            metrics.request();
            if (!shortCodeValidator.isValid(shortCode)) {
                metrics.invalidCode();
                return noStore(HttpStatus.BAD_REQUEST);
            }
            if (!rateLimiter.allow(request.getRemoteAddr())) {
                metrics.rateLimited();
                return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                        .header(HttpHeaders.RETRY_AFTER, "60")
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            }
            try {
                String authorization = request.getHeader("Authorization");
                var resolved = authorization == null ? redirectService.resolveDetailed(shortCode)
                        : redirectService.resolveDetailed(shortCode,authorization);
                if (resolved.isEmpty()) return noStore(HttpStatus.NOT_FOUND);
                metrics.redirected();
                if ("GET".equalsIgnoreCase(request.getMethod())) {
                    clickEventProducer.submit(clickEventMetadataExtractor.extract(resolved.get(), request));
                }
                return ResponseEntity.status(HttpStatus.FOUND)
                        .location(URI.create(resolved.get().destination()))
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            } catch (RedirectService.PasswordRequired locked) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .header(HttpHeaders.WWW_AUTHENTICATE, "Basic realm=\"Shortly " + shortCode + "\", charset=\"UTF-8\"")
                        .header(HttpHeaders.CACHE_CONTROL, "no-store").build();
            } catch (InvalidStoredDestinationException exception) {
                return noStore(HttpStatus.NOT_FOUND);
            } catch (RedirectOverloadException exception) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .header(HttpHeaders.RETRY_AFTER, "1")
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            } catch (DataAccessException exception) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .header(HttpHeaders.RETRY_AFTER, "1")
                        .header(HttpHeaders.CACHE_CONTROL, "no-store")
                        .build();
            }
        } finally {
            metrics.stopRedirectTimer(timer);
        }
    }

    private ResponseEntity<Void> noStore(HttpStatus status) {
        return ResponseEntity.status(status).header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }
}

package com.gogul.urlshortener.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.gogul.urlshortener.service.RedirectMetrics;
import com.gogul.urlshortener.service.RedirectRateLimiter;
import com.gogul.urlshortener.service.RedirectService;
import com.gogul.urlshortener.service.ShortCodeValidator;
import com.gogul.urlshortener.analytics.ClickEventMetadataExtractor;
import com.gogul.urlshortener.analytics.ClickEventProducer;
import com.gogul.urlshortener.analytics.ResolvedRedirect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class PublicRedirectControllerTest {

    private final RedirectService redirectService = mock(RedirectService.class);
    private final ShortCodeValidator shortCodeValidator = new ShortCodeValidator();
    private final RedirectRateLimiter rateLimiter = mock(RedirectRateLimiter.class);
    private final RedirectMetrics metrics = mock(RedirectMetrics.class);
    private final ClickEventMetadataExtractor metadataExtractor = mock(ClickEventMetadataExtractor.class);
    private final ClickEventProducer clickEventProducer = mock(ClickEventProducer.class);
    private PublicRedirectController controller;

    @BeforeEach
    void setUp() {
        controller = new PublicRedirectController(redirectService, shortCodeValidator, rateLimiter, metrics, metadataExtractor, clickEventProducer);
        when(rateLimiter.allow("127.0.0.1")).thenReturn(true);
    }

    @Test
    void returns302LocationAndNoStoreForValidCode() {
        when(redirectService.resolveDetailed("abc123")).thenReturn(Optional.of(new ResolvedRedirect(1L, "abc123", "https://example.com/path?q=1#part")));

        var response = controller.redirect("abc123", request("127.0.0.1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(response.getHeaders().getLocation()).hasToString("https://example.com/path?q=1#part");
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void returns404ForConfirmedMissingCode() {
        when(redirectService.resolveDetailed("abc123")).thenReturn(Optional.empty());

        var response = controller.redirect("abc123", request("127.0.0.1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void rejectsInvalidShortCodeBeforeRateLimiterOrServices() {
        var response = controller.redirect("../bad", request("127.0.0.1"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    private jakarta.servlet.http.HttpServletRequest request(String remoteAddress) {
        var request = mock(jakarta.servlet.http.HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn(remoteAddress);
        return request;
    }
}

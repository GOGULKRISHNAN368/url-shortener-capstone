package com.gogul.urlshortener.service;

import java.util.Optional;

import com.gogul.urlshortener.model.CachedLink;
import com.gogul.urlshortener.analytics.ResolvedRedirect;
import com.gogul.urlshortener.repository.UrlRepository;
import org.springframework.stereotype.Service;

@Service
public class RedirectService {

    private final UrlRepository urlRepository;
    private final UrlCacheService cacheService;
    private final DestinationUrlValidator destinationValidator;
    private final RedirectMetrics metrics;

    public RedirectService(
            UrlRepository urlRepository,
            UrlCacheService cacheService,
            DestinationUrlValidator destinationValidator,
            RedirectMetrics metrics) {
        this.urlRepository = urlRepository;
        this.cacheService = cacheService;
        this.destinationValidator = destinationValidator;
        this.metrics = metrics;
    }

    public Optional<String> resolve(String shortCode) {
        return resolveDetailed(shortCode).map(ResolvedRedirect::destination);
    }

    public Optional<ResolvedRedirect> resolveDetailed(String shortCode) {
        Optional<CachedLink> link = cacheService.resolve(shortCode,
                () -> urlRepository.findByShortCode(shortCode).map(CachedLink::positive));
        if (link.isEmpty()) {
            metrics.missing();
            return Optional.empty();
        }
        return Optional.of(new ResolvedRedirect(
                link.get().id(),
                link.get().shortCode(),
                destinationValidator.validateStored(link.get().originalUrl()).toString()));
    }

    public void invalidate(String shortCode) {
        cacheService.invalidate(shortCode);
    }
}

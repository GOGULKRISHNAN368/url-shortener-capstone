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
        return resolveDetailed(shortCode, null);
    }

    public static class PasswordRequired extends RuntimeException {}

    public Optional<ResolvedRedirect> resolveDetailed(String shortCode, String authorization) {
        Optional<CachedLink> link = cacheService.resolve(shortCode+":"+urlRepository.revision(shortCode),
                () -> urlRepository.findByShortCode(shortCode).map(CachedLink::positive));
        if (link.isEmpty()) {
            metrics.missing();
            return Optional.empty();
        }
        var item = link.get();
        if (item.expiresAt()!=null && !item.expiresAt().isAfter(java.time.OffsetDateTime.now())) return Optional.empty();
        if (item.locked()) {
            if (authorization==null || !authorization.startsWith("Basic ") || authorization.length()>512)
                throw new PasswordRequired();
            String credentials;
            try {
                credentials = new String(java.util.Base64.getDecoder().decode(authorization.substring(6)),
                        java.nio.charset.StandardCharsets.UTF_8);
            } catch (IllegalArgumentException invalid) {
                throw new PasswordRequired();
            }
            int separator = credentials.indexOf(':');
            if (separator<0) throw new PasswordRequired();
            String password = credentials.substring(separator+1);
            if (password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72 ||
                    !new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().matches(
                        password,urlRepository.passwordHash(item.id()))) throw new PasswordRequired();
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

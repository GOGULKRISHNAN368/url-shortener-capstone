package com.gogul.urlshortener.service;

import java.net.URI;
import java.util.List;

import com.gogul.urlshortener.client.SafeBrowsingLookupClient;
import com.gogul.urlshortener.dto.CreateLinkResponse;
import com.gogul.urlshortener.dto.LinkPageResponse;
import com.gogul.urlshortener.exception.IdempotencyConflictException;
import com.gogul.urlshortener.exception.InvalidUrlException;
import com.gogul.urlshortener.model.UrlRecord;
import com.gogul.urlshortener.model.LinkListRecord;
import com.gogul.urlshortener.repository.LinkCreationRequestRepository;
import com.gogul.urlshortener.repository.UrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.stereotype.Service;

@Service
public class LinkService {

    private final SnowflakeIdGenerator idGenerator;
    private final Base62Encoder base62Encoder;
    private final UrlRepository urlRepository;
    private final LinkCreationRequestRepository linkCreationRequestRepository;
    private final SafeBrowsingLookupClient safeBrowsingLookupClient;
    private final UrlCacheService urlCacheService;
    private final String shortUrlBaseUrl;

    public LinkService(
            SnowflakeIdGenerator idGenerator,
            Base62Encoder base62Encoder,
            UrlRepository urlRepository,
            SafeBrowsingLookupClient safeBrowsingLookupClient,
            LinkCreationRequestRepository linkCreationRequestRepository,
            UrlCacheService urlCacheService,
            @Value("${app.short-url-base-url:http://localhost:8080/r}") String shortUrlBaseUrl) {
        this.idGenerator = idGenerator;
        this.base62Encoder = base62Encoder;
        this.urlRepository = urlRepository;
        this.safeBrowsingLookupClient = safeBrowsingLookupClient;
        this.linkCreationRequestRepository = linkCreationRequestRepository;
        this.urlCacheService = urlCacheService;
        this.shortUrlBaseUrl = shortUrlBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public CreateLinkResponse createLink(String destinationUrl, long userId, String idempotencyKey) {
        return createLink(destinationUrl, userId, idempotencyKey, null, null, null);
    }

    private boolean validAlias(String alias) {
        return alias != null && alias.matches("[A-Za-z0-9]{3,64}")
                && !java.util.Set.of("auth","dashboard","api","assets","login","oauth2","error","actuator","preview")
                    .contains(alias.toLowerCase(java.util.Locale.ROOT));
    }

    public boolean available(String alias) {
        return validAlias(alias) && urlRepository.findByShortCode(alias).isEmpty();
    }

    @Transactional
    public CreateLinkResponse createLink(String destinationUrl, long userId, String idempotencyKey, String alias,
            java.time.OffsetDateTime expiresAt, String password) {
        if (expiresAt != null && !expiresAt.isAfter(java.time.OffsetDateTime.now()))
            throw new InvalidUrlException("Expiry must be in the future");
        if (password != null && (password.length() < 8 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72))
            throw new InvalidUrlException("Use at least 8 characters and at most 72 bytes");
        if (alias != null && !validAlias(alias)) throw new InvalidUrlException("Invalid or reserved alias");
        urlRepository.lockRequest(userId, idempotencyKey);
        String validatedUrl = validateAndNormalize(destinationUrl);
        linkCreationRequestRepository.find(userId, idempotencyKey).ifPresent(existing -> {
            if (!existing.destinationUrl().equals(validatedUrl)) {
                throw new IdempotencyConflictException("The idempotency key was already used for another destination URL");
            }
        });
        var existingRequest = linkCreationRequestRepository.find(userId, idempotencyKey);
        if (existingRequest.isPresent()) {
            return urlRepository.findById(existingRequest.get().urlId())
                    .map(link -> {
                        if (alias != null && !alias.equals(link.shortCode()))
                            throw new IdempotencyConflictException("Alias differs from the original request");
                        return toResponse(link);
                    })
                    .orElseThrow(() -> new IllegalStateException("The idempotent link record is missing"));
        }

        safeBrowsingLookupClient.checkSafe(validatedUrl);
        long id = idGenerator.nextId();
        String shortCode = alias == null ? base62Encoder.encode(id) : alias;
        UrlRecord savedUrl;
        try {
            savedUrl = password == null && expiresAt == null
                    ? urlRepository.save(id, validatedUrl, shortCode, userId)
                    : urlRepository.saveControlled(id, validatedUrl, shortCode, userId, expiresAt,
                        password == null ? null : new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12).encode(password));
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw new IdempotencyConflictException("Short code unavailable");
        }

        try {
            linkCreationRequestRepository.save(userId, idempotencyKey, validatedUrl, savedUrl.id());
        } catch (DataIntegrityViolationException exception) {
            urlRepository.deleteById(savedUrl.id());
            var concurrentRequest = linkCreationRequestRepository.find(userId, idempotencyKey)
                    .orElseThrow(() -> exception);
            if (!concurrentRequest.destinationUrl().equals(validatedUrl)) {
                throw new IdempotencyConflictException("The idempotency key was already used for another destination URL");
            }
            return urlRepository.findById(concurrentRequest.urlId())
                    .map(this::toResponse)
                    .orElseThrow(() -> new IllegalStateException("The concurrent idempotent link record is missing"));
        }

        invalidateAfterCommit(shortCode+":0");

        return toResponse(savedUrl);
    }

    @Transactional(readOnly = true)
    public List<CreateLinkResponse> findLinksForUser(long userId) {
        return urlRepository.findByUserId(userId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public LinkPageResponse findLinksForUser(long userId, int page, int size, String search, String sort) {
        int safeSize = Math.min(Math.max(1, size), 100);
        int safePage = Math.min(Math.max(0, page), Integer.MAX_VALUE / safeSize);
        String safeSearch = search == null ? "" : search.trim();
        String safeSort = switch (sort == null ? "newest" : sort) {
            case "oldest" -> sort;
            default -> "newest";
        };
        long totalElements = urlRepository.countByUserId(userId, safeSearch);
        int totalPages = (int) Math.ceil(totalElements / (double) safeSize);
        int offset = safePage * safeSize;
        List<CreateLinkResponse> content = safePage >= totalPages && totalPages > 0
                ? List.of()
                : urlRepository.findPageByUserId(userId, safeSearch, safeSort, safeSize, offset)
                        .stream().map(this::toResponse).toList();
        return new LinkPageResponse(content, totalElements, safePage, safeSize, totalPages);
    }

    private CreateLinkResponse toResponse(UrlRecord urlRecord) {
        return new CreateLinkResponse(
                urlRecord.id(),
                urlRecord.originalUrl(),
                urlRecord.shortCode(),
                shortUrlBaseUrl + "/" + urlRecord.shortCode(),
                urlRecord.createdAt());
    }

    private CreateLinkResponse toResponse(LinkListRecord link) {
        return new CreateLinkResponse(link.id(), link.originalUrl(), link.shortCode(), shortUrlBaseUrl + "/" + link.shortCode(),
                link.createdAt(), link.totalClicks(), link.uniqueVisitors());
    }

    @Transactional
    public void edit(long owner,String code,String destination) {
        String url=validateAndNormalize(destination);
        safeBrowsingLookupClient.checkSafe(url);
        long previous=urlRepository.change(owner,code,url);
        invalidateAfterCommit(code+":"+previous);
    }

    @Transactional
    public void remove(long owner,String code) {
        long previous=urlRepository.change(owner,code,null);
        invalidateAfterCommit(code+":"+previous);
    }

    private String validateAndNormalize(String destinationUrl) {
        String normalizedUrl = destinationUrl == null ? "" : destinationUrl.trim();
        if (normalizedUrl.isBlank()) {
            throw new InvalidUrlException("destinationUrl is required");
        }

        try {
            URI uri = URI.create(normalizedUrl);
            boolean supportedScheme = "http".equalsIgnoreCase(uri.getScheme())
                    || "https".equalsIgnoreCase(uri.getScheme());
            if (!supportedScheme || uri.getHost() == null || uri.getHost().isBlank()) {
                throw new InvalidUrlException("destinationUrl must be a valid HTTP or HTTPS URL");
            }
            return normalizedUrl;
        } catch (IllegalArgumentException exception) {
            throw new InvalidUrlException("destinationUrl must be a valid HTTP or HTTPS URL");
        }
    }

    private void invalidateAfterCommit(String shortCode) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            urlCacheService.invalidate(shortCode);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                urlCacheService.invalidate(shortCode);
            }
        });
    }
}

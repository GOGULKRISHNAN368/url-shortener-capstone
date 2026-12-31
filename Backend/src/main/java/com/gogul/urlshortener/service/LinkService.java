package com.gogul.urlshortener.service;

import java.net.URI;
import java.util.List;

import com.gogul.urlshortener.client.SafeBrowsingLookupClient;
import com.gogul.urlshortener.dto.CreateLinkResponse;
import com.gogul.urlshortener.exception.IdempotencyConflictException;
import com.gogul.urlshortener.exception.InvalidUrlException;
import com.gogul.urlshortener.model.UrlRecord;
import com.gogul.urlshortener.repository.LinkCreationRequestRepository;
import com.gogul.urlshortener.repository.UrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;

@Service
public class LinkService {

    private final SnowflakeIdGenerator idGenerator;
    private final Base62Encoder base62Encoder;
    private final UrlRepository urlRepository;
    private final LinkCreationRequestRepository linkCreationRequestRepository;
    private final SafeBrowsingLookupClient safeBrowsingLookupClient;
    private final String shortUrlBaseUrl;

    public LinkService(
            SnowflakeIdGenerator idGenerator,
            Base62Encoder base62Encoder,
            UrlRepository urlRepository,
            SafeBrowsingLookupClient safeBrowsingLookupClient,
            LinkCreationRequestRepository linkCreationRequestRepository,
            @Value("${app.short-url-base-url:http://localhost:8080/r}") String shortUrlBaseUrl) {
        this.idGenerator = idGenerator;
        this.base62Encoder = base62Encoder;
        this.urlRepository = urlRepository;
        this.safeBrowsingLookupClient = safeBrowsingLookupClient;
        this.linkCreationRequestRepository = linkCreationRequestRepository;
        this.shortUrlBaseUrl = shortUrlBaseUrl.replaceAll("/+$", "");
    }

    @Transactional
    public CreateLinkResponse createLink(String destinationUrl, long userId, String idempotencyKey) {
        String validatedUrl = validateAndNormalize(destinationUrl);
        linkCreationRequestRepository.find(userId, idempotencyKey).ifPresent(existing -> {
            if (!existing.destinationUrl().equals(validatedUrl)) {
                throw new IdempotencyConflictException("The idempotency key was already used for another destination URL");
            }
        });
        var existingRequest = linkCreationRequestRepository.find(userId, idempotencyKey);
        if (existingRequest.isPresent()) {
            return urlRepository.findById(existingRequest.get().urlId())
                    .map(this::toResponse)
                    .orElseThrow(() -> new IllegalStateException("The idempotent link record is missing"));
        }

        safeBrowsingLookupClient.checkSafe(validatedUrl);
        long id = idGenerator.nextId();
        String shortCode = base62Encoder.encode(id);
        UrlRecord savedUrl = urlRepository.save(id, validatedUrl, shortCode, userId);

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

        return toResponse(savedUrl);
    }

    @Transactional(readOnly = true)
    public List<CreateLinkResponse> findLinksForUser(long userId) {
        return urlRepository.findByUserId(userId).stream().map(this::toResponse).toList();
    }

    private CreateLinkResponse toResponse(UrlRecord urlRecord) {
        return new CreateLinkResponse(
                urlRecord.id(),
                urlRecord.originalUrl(),
                urlRecord.shortCode(),
                shortUrlBaseUrl + "/" + urlRecord.shortCode(),
                urlRecord.createdAt());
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
}

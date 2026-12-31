package com.gogul.urlshortener.service;

import java.net.URI;

import com.gogul.urlshortener.client.SafeBrowsingLookupClient;
import com.gogul.urlshortener.dto.CreateLinkResponse;
import com.gogul.urlshortener.exception.InvalidUrlException;
import com.gogul.urlshortener.model.UrlRecord;
import com.gogul.urlshortener.repository.UrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LinkService {

    private final SnowflakeIdGenerator idGenerator;
    private final Base62Encoder base62Encoder;
    private final UrlRepository urlRepository;
    private final SafeBrowsingLookupClient safeBrowsingLookupClient;
    private final String shortUrlBaseUrl;

    public LinkService(
            SnowflakeIdGenerator idGenerator,
            Base62Encoder base62Encoder,
            UrlRepository urlRepository,
            SafeBrowsingLookupClient safeBrowsingLookupClient,
            @Value("${app.short-url-base-url:http://localhost:8080/r}") String shortUrlBaseUrl) {
        this.idGenerator = idGenerator;
        this.base62Encoder = base62Encoder;
        this.urlRepository = urlRepository;
        this.safeBrowsingLookupClient = safeBrowsingLookupClient;
        this.shortUrlBaseUrl = shortUrlBaseUrl.replaceAll("/+$", "");
    }

    public CreateLinkResponse createLink(String destinationUrl) {
        String validatedUrl = validateAndNormalize(destinationUrl);
        safeBrowsingLookupClient.checkSafe(validatedUrl);
        long id = idGenerator.nextId();
        String shortCode = base62Encoder.encode(id);
        UrlRecord savedUrl = urlRepository.save(id, validatedUrl, shortCode);

        return new CreateLinkResponse(
                savedUrl.id(),
                savedUrl.originalUrl(),
                savedUrl.shortCode(),
                shortUrlBaseUrl + "/" + savedUrl.shortCode(),
                savedUrl.createdAt());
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

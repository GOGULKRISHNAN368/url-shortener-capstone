package com.gogul.urlshortener.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.Optional;

import com.gogul.urlshortener.client.SafeBrowsingLookupClient;
import com.gogul.urlshortener.model.UrlRecord;
import com.gogul.urlshortener.repository.LinkCreationRequestRepository;
import com.gogul.urlshortener.repository.UrlRepository;
import org.junit.jupiter.api.Test;

class LinkServiceTest {

    private final SnowflakeIdGenerator idGenerator = mock(SnowflakeIdGenerator.class);
    private final Base62Encoder base62Encoder = mock(Base62Encoder.class);
    private final UrlRepository urlRepository = mock(UrlRepository.class);
    private final SafeBrowsingLookupClient safeBrowsing = mock(SafeBrowsingLookupClient.class);
    private final LinkCreationRequestRepository idempotency = mock(LinkCreationRequestRepository.class);
    private final LinkService linkService = new LinkService(idGenerator, base62Encoder, urlRepository, safeBrowsing, idempotency, "http://localhost:8080/r");

    @Test
    void createsLinkForAuthenticatedOwner() {
        UrlRecord saved = new UrlRecord(10L, "https://example.com", "a", OffsetDateTime.now(), 42L);
        when(idempotency.find(42L, "request-key-123456")).thenReturn(Optional.empty());
        when(idGenerator.nextId()).thenReturn(10L);
        when(base62Encoder.encode(10L)).thenReturn("a");
        when(urlRepository.save(10L, "https://example.com", "a", 42L)).thenReturn(saved);

        var response = linkService.createLink(" https://example.com ", 42L, "request-key-123456");

        assertThat(response.shortUrl()).isEqualTo("http://localhost:8080/r/a");
        verify(safeBrowsing).checkSafe("https://example.com");
        verify(idempotency).save(42L, "request-key-123456", "https://example.com", 10L);
    }

    @Test
    void replaysExistingIdempotentRequestWithoutCallingSafeBrowsingOrGeneratingAnotherId() {
        var request = new LinkCreationRequestRepository.RequestRecord(42L, "request-key-123456", "https://example.com", 10L, OffsetDateTime.now());
        when(idempotency.find(42L, "request-key-123456")).thenReturn(Optional.of(request));
        when(urlRepository.findById(10L)).thenReturn(Optional.of(new UrlRecord(10L, "https://example.com", "a", OffsetDateTime.now(), 42L)));

        var response = linkService.createLink("https://example.com", 42L, "request-key-123456");

        assertThat(response.shortCode()).isEqualTo("a");
        verify(safeBrowsing, never()).checkSafe(any());
        verify(idGenerator, never()).nextId();
        verify(urlRepository, never()).save(any(Long.class), any(String.class), any(String.class), eq(42L));
    }
}

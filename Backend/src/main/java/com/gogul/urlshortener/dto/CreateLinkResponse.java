package com.gogul.urlshortener.dto;

import java.time.OffsetDateTime;

public record CreateLinkResponse(
        long id,
        String originalUrl,
        String shortCode,
        String shortUrl,
        OffsetDateTime createdAt) {
}

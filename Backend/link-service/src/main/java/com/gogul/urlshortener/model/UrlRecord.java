package com.gogul.urlshortener.model;

import java.time.OffsetDateTime;

public record UrlRecord(
        long id,
        String originalUrl,
        String shortCode,
        OffsetDateTime createdAt,
        Long userId) {
}

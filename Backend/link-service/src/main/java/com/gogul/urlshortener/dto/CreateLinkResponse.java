package com.gogul.urlshortener.dto;

import java.time.OffsetDateTime;

public record CreateLinkResponse(
        long id,
        String originalUrl,
        String shortCode,
        String shortUrl,
        OffsetDateTime createdAt,
        long totalClicks,
        long uniqueVisitors) {
    public String getExactId() { return Long.toString(id); }

    public CreateLinkResponse(long id, String originalUrl, String shortCode, String shortUrl, OffsetDateTime createdAt) {
        this(id, originalUrl, shortCode, shortUrl, createdAt, 0, 0);
    }
}

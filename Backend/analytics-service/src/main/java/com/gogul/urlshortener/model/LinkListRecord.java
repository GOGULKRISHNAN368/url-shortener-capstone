package com.gogul.urlshortener.model;

import java.time.OffsetDateTime;

public record LinkListRecord(
        long id,
        String originalUrl,
        String shortCode,
        OffsetDateTime createdAt,
        Long userId,
        long totalClicks,
        long uniqueVisitors) {
}

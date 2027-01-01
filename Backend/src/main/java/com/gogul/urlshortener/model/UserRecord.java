package com.gogul.urlshortener.model;

import java.time.OffsetDateTime;

public record UserRecord(
        long id,
        String googleId,
        String name,
        String email,
        String profilePicture,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime lastLoginAt) {
}

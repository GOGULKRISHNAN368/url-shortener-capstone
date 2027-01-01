package com.gogul.urlshortener.model;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record CachedLink(
        int version,
        long id,
        String shortCode,
        String originalUrl,
        OffsetDateTime createdAt,
        boolean negative, OffsetDateTime expiresAt, boolean locked) {

    public static CachedLink positive(UrlRecord url) {
        return new CachedLink(2, url.id(), url.shortCode(), url.originalUrl(), url.createdAt(), false, url.expiresAt(), url.locked());
    }

    public static CachedLink missing() {
        return new CachedLink(2, 0, "", "", null, true, null, false);
    }

    @JsonIgnore
    public boolean isUsable() {
        return version == 2 && (negative || (id > 0 && shortCode != null && !shortCode.isBlank()
                && originalUrl != null && !originalUrl.isBlank() && createdAt != null));
    }
}

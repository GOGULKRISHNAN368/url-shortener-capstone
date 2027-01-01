package com.gogul.urlshortener.model;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.annotation.JsonIgnore;

public record CachedLink(
        int version,
        long id,
        String shortCode,
        String originalUrl,
        OffsetDateTime createdAt,
        boolean negative) {

    public static CachedLink positive(UrlRecord url) {
        return new CachedLink(1, url.id(), url.shortCode(), url.originalUrl(), url.createdAt(), false);
    }

    public static CachedLink missing() {
        return new CachedLink(1, 0, "", "", null, true);
    }

    @JsonIgnore
    public boolean isUsable() {
        return version == 1 && (negative || (id > 0 && shortCode != null && !shortCode.isBlank()
                && originalUrl != null && !originalUrl.isBlank() && createdAt != null));
    }
}

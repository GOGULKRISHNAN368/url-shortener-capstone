package com.gogul.urlshortener.model;

import java.time.OffsetDateTime;

public record UrlRecord(
        long id,
        String originalUrl,
        String shortCode,
        OffsetDateTime createdAt,
        Long userId, OffsetDateTime expiresAt, boolean locked) {
    public UrlRecord(long id,String url,String code,OffsetDateTime created,Long owner) {
        this(id,url,code,created,owner,null,false);
    }
}

package com.gogul.urlshortener.dto;

public record TopLinkAnalyticsResponse(long linkId, String shortCode, String originalUrl, long totalClicks, long uniqueVisitors) {
    public String getExactId() { return Long.toString(linkId); }
}

package com.gogul.urlshortener.dto;

public record AnalyticsPointResponse(String bucket, long total, long likelyHuman, long bot, long suspicious, long unknown) {
}

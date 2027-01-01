package com.gogul.urlshortener.analytics;

public record ResolvedRedirect(long linkId, String shortCode, String destination) {
}

package com.gogul.urlshortener.analytics;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record ClickEvent(
        UUID eventId,
        int schemaVersion,
        long linkId,
        String shortCode,
        OffsetDateTime eventTimestamp,
        String requestMethod,
        String userAgent,
        String referrerDomain,
        Map<String, String> navigationHeaders,
        String visitorHash,
        String countryCode,
        String countryName,
        String city,
        String wafBotClassification) {
}

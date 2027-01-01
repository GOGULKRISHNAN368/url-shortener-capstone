package com.gogul.urlshortener.dto;

import java.time.LocalDate;

public record AnalyticsOverviewResponse(
        long totalClicks,
        long likelyHumanClicks,
        long estimatedUniqueVisitors,
        long returningVisitors,
        long botRequests,
        long suspiciousTraffic,
        long unknownTraffic,
        LocalDate from,
        LocalDate to,
        String lastUpdated) {
}

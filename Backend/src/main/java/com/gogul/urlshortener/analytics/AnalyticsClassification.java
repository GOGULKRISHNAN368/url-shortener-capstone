package com.gogul.urlshortener.analytics;

public record AnalyticsClassification(
        String trafficType,
        int botScore,
        String botName,
        String reasons,
        String detectionSource) {

    public static AnalyticsClassification unknown() {
        return new AnalyticsClassification("UNKNOWN", 0, null, "insufficient signals", "local-heuristics-v1");
    }
}

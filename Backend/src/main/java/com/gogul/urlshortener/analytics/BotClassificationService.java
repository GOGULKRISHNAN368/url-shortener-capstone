package com.gogul.urlshortener.analytics;

import java.util.ArrayList;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class BotClassificationService {
    private final StringRedisTemplate redisTemplate;
    private final String behaviorPrefix;
    private final AnalyticsMetrics metrics;

    public BotClassificationService(StringRedisTemplate redisTemplate,
            @Value("${app.analytics.behavior-key-prefix:shortly:analytics:behavior:}") String behaviorPrefix,
            AnalyticsMetrics metrics) {
        this.redisTemplate = redisTemplate;
        this.behaviorPrefix = behaviorPrefix;
        this.metrics = metrics;
    }

    public AnalyticsClassification classify(ClickEvent event, DeviceInfo device) {
        ArrayList<String> reasons = new ArrayList<>();
        int score = 0;
        String ua = event.userAgent().toLowerCase(Locale.ROOT);
        if (device.robot()) { score += 90; reasons.add("known crawler signature"); }
        if (containsBotWord(ua)) { score += 70; reasons.add("automated client user-agent"); }
        if (event.navigationHeaders().isEmpty()) { score += 10; reasons.add("missing navigation headers"); }
        if ("GET".equals(event.requestMethod()) && "document".equalsIgnoreCase(event.navigationHeaders().get("sec-fetch-dest"))) score -= 10;
        long recentRequests = recentVisitorRequests(event);
        if (recentRequests > 30) { score += 35; reasons.add("high visitor request frequency"); }
        if (event.wafBotClassification() != null && !event.wafBotClassification().isBlank()) {
            score += 80; reasons.add("trusted WAF classification");
        }
        score = Math.max(0, Math.min(100, score));
        String type = score >= 70 ? "BOT" : score >= 35 ? "SUSPICIOUS" : score == 0 ? "UNKNOWN" : "LIKELY_HUMAN";
        return new AnalyticsClassification(type, score, device.robotName(), reasons.isEmpty() ? "no strong signals" : String.join(", ", reasons), "local-heuristics-v1");
    }

    private long recentVisitorRequests(ClickEvent event) {
        if ("unknown".equals(event.visitorHash())) return 0;
        try {
            String key = behaviorPrefix + event.visitorHash();
            Boolean firstDelivery = redisTemplate.opsForValue().setIfAbsent(
                    behaviorPrefix + "event:" + event.eventId(), "1", java.time.Duration.ofDays(2));
            if (Boolean.FALSE.equals(firstDelivery)) return 0;
            Long count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1) redisTemplate.expire(key, java.time.Duration.ofMinutes(1));
            return count == null ? 0 : count;
        } catch (RuntimeException ignored) {
            metrics.behaviorFailure();
            return 0;
        }
    }

    private boolean containsBotWord(String value) {
        return value.contains("bot") || value.contains("crawler") || value.contains("spider")
                || value.contains("headless") || value.contains("curl/") || value.contains("wget/")
                || value.contains("python-requests") || value.contains("go-http-client");
    }
}

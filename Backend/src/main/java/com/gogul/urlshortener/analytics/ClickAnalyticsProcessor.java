package com.gogul.urlshortener.analytics;

import java.sql.Timestamp;
import java.util.Map;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Component
@ConditionalOnProperty(name = "app.analytics.enabled", havingValue = "true", matchIfMissing = true)
public class ClickAnalyticsProcessor {
    private final JdbcTemplate jdbcTemplate;
    private final DeviceDetectionService deviceDetectionService;
    private final BotClassificationService botClassificationService;
    private final AnalyticsMetrics metrics;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;

    public ClickAnalyticsProcessor(JdbcTemplate jdbcTemplate,
            DeviceDetectionService deviceDetectionService,
            BotClassificationService botClassificationService,
            AnalyticsMetrics metrics,
            com.fasterxml.jackson.databind.ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.deviceDetectionService = deviceDetectionService;
        this.botClassificationService = botClassificationService;
        this.metrics = metrics;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.analytics.click-topic:shortly-click-events}",
            groupId = "${app.analytics.consumer-group:shortly-analytics-consumer}",
            containerFactory = "kafkaListenerContainerFactory")
    @Transactional
    public void consume(ClickEvent event) {
        var timer = metrics.startProcessing();
        try {
            validate(event);
            int inserted = insertBaseEvent(event);
            if (inserted == 0) {
                metrics.duplicate();
                return;
            }
            DeviceInfo device = deviceDetectionService.detect(event.userAgent());
            AnalyticsClassification classification = botClassificationService.classify(event, device);
            updateEnrichment(event, device, classification);
            updateDailyAggregate(event, classification);
            metrics.processed();
        } catch (RuntimeException exception) {
            metrics.processingFailure();
            throw exception;
        } finally {
            metrics.stopProcessing(timer);
        }
    }

    private int insertBaseEvent(ClickEvent event) {
        return jdbcTemplate.update("""
                INSERT INTO click_events (
                    event_id, link_id, short_code, clicked_at, request_method, user_agent,
                    referrer_domain, navigation_headers, visitor_hash, country_code,
                    country_name, city, device_type, browser, browser_version,
                    operating_system, operating_system_version, traffic_source, traffic_type)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?, ?, ?,
                        'Unknown', 'Unknown', 'Unknown', 'Unknown', 'Unknown', ?, 'UNKNOWN')
                ON CONFLICT (event_id) DO NOTHING
                """,
                event.eventId(), event.linkId(), event.shortCode(), Timestamp.from(event.eventTimestamp().toInstant()),
                event.requestMethod(), event.userAgent(), event.referrerDomain(), json(event.navigationHeaders()),
                event.visitorHash(), event.countryCode(), event.countryName(), event.city(), trafficSource(event.referrerDomain()));
    }

    private void updateEnrichment(ClickEvent event, DeviceInfo device, AnalyticsClassification classification) {
        jdbcTemplate.update("""
                UPDATE click_events
                SET device_type = ?, browser = ?, browser_version = ?, operating_system = ?,
                    operating_system_version = ?, traffic_type = ?, bot_score = ?, bot_name = ?,
                    detection_reasons = ?, detection_source = ?, detection_version = 'v1',
                    processed_at = CURRENT_TIMESTAMP
                WHERE event_id = ?
                """, device.deviceType(), device.browser(), device.browserVersion(), device.operatingSystem(),
                device.operatingSystemVersion(), classification.trafficType(), classification.botScore(),
                classification.botName(), classification.reasons(), classification.detectionSource(), event.eventId());
    }

    private void updateDailyAggregate(ClickEvent event, AnalyticsClassification classification) {
        // These values are written to BIGINT columns. Passing strings makes PostgreSQL
        // reject the whole transaction and sends otherwise valid events to the DLT.
        long human = "LIKELY_HUMAN".equals(classification.trafficType()) ? 1L : 0L;
        long bot = "BOT".equals(classification.trafficType()) ? 1L : 0L;
        long suspicious = "SUSPICIOUS".equals(classification.trafficType()) ? 1L : 0L;
        long unknown = "UNKNOWN".equals(classification.trafficType()) ? 1L : 0L;
        jdbcTemplate.update("""
                INSERT INTO link_daily_analytics
                    (link_id, analytics_date, total_clicks, likely_human_clicks, bot_clicks, suspicious_clicks, unknown_clicks)
                VALUES (?, CAST(? AS date), 1, ?, ?, ?, ?)
                ON CONFLICT (link_id, analytics_date) DO UPDATE SET
                    total_clicks = link_daily_analytics.total_clicks + 1,
                    likely_human_clicks = link_daily_analytics.likely_human_clicks + EXCLUDED.likely_human_clicks,
                    bot_clicks = link_daily_analytics.bot_clicks + EXCLUDED.bot_clicks,
                    suspicious_clicks = link_daily_analytics.suspicious_clicks + EXCLUDED.suspicious_clicks,
                    unknown_clicks = link_daily_analytics.unknown_clicks + EXCLUDED.unknown_clicks
                """, event.linkId(), event.eventTimestamp().toLocalDate().toString(), human, bot, suspicious, unknown);
    }

    private String trafficSource(String referrerDomain) {
        if (referrerDomain == null || referrerDomain.isBlank()) return "DIRECT_UNKNOWN";
        String domain = referrerDomain.toLowerCase();
        if (domain.contains("google.") || domain.contains("bing.") || domain.contains("duckduckgo.")) return "SEARCH";
        if (domain.contains("facebook.") || domain.contains("instagram.") || domain.contains("linkedin.")
                || domain.contains("twitter.") || domain.contains("t.co") || domain.contains("youtube.")) return "SOCIAL";
        return "REFERRAL";
    }

    private String json(Map<String, String> headers) {
        try {
            return objectMapper.writeValueAsString(headers == null ? Map.of() : headers);
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            return "{}";
        }
    }

    private void validate(ClickEvent event) {
        if (event == null || event.schemaVersion() != 1 || event.eventId() == null || event.linkId() <= 0
                || event.eventTimestamp() == null || !"GET".equalsIgnoreCase(event.requestMethod())) {
            throw new IllegalArgumentException("Unsupported or invalid click event");
        }
        if (event.shortCode() == null || event.shortCode().isBlank() || event.shortCode().length() > 64) {
            throw new IllegalArgumentException("Invalid click event short code");
        }
    }
}

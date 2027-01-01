package com.gogul.urlshortener.analytics;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.gogul.urlshortener.dto.AnalyticsBreakdownResponse;
import com.gogul.urlshortener.dto.AnalyticsOverviewResponse;
import com.gogul.urlshortener.dto.AnalyticsPointResponse;
import com.gogul.urlshortener.dto.LinkAnalyticsResponse;
import com.gogul.urlshortener.dto.TopLinkAnalyticsResponse;
import com.gogul.urlshortener.exception.AnalyticsLinkNotFoundException;
import com.gogul.urlshortener.exception.InvalidAnalyticsRangeException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AnalyticsService {
    private final JdbcTemplate jdbcTemplate;
    private final int retentionDays;

    public AnalyticsService(JdbcTemplate jdbcTemplate,
            @Value("${app.analytics.retention-days:730}") int retentionDays) {
        this.jdbcTemplate = jdbcTemplate;
        this.retentionDays = Math.max(1, retentionDays);
    }

    public AnalyticsRange range(String from, String to) {
        LocalDate end = parseDate(to, LocalDate.now(ZoneOffset.UTC));
        LocalDate start = parseDate(from, end.minusDays(29));
        if (start.isAfter(end)) throw new InvalidAnalyticsRangeException("from must be on or before to");
        if (start.plusDays(retentionDays).isBefore(end)) throw new InvalidAnalyticsRangeException("The requested range exceeds the retention window");
        if (start.plusDays(366).isBefore(end)) throw new InvalidAnalyticsRangeException("The maximum analytics range is 366 days");
        return new AnalyticsRange(start, end, start.atStartOfDay().atOffset(ZoneOffset.UTC), end.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC));
    }

    public AnalyticsOverviewResponse overview(long userId, AnalyticsRange range, Long linkId) {
        String filter = linkFilter(linkId);
        Object[] args = args(userId, range, linkId);
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) AS total,
                       COUNT(DISTINCT ce.visitor_hash) FILTER (WHERE ce.visitor_hash <> 'unknown' AND ce.visits > 1) AS returning_count,
                       COUNT(*) FILTER (WHERE ce.traffic_type = 'LIKELY_HUMAN') AS human,
                       COUNT(DISTINCT ce.visitor_hash) FILTER (WHERE ce.visitor_hash <> 'unknown') AS visitors,
                       COUNT(*) FILTER (WHERE ce.traffic_type = 'BOT') AS bots,
                       COUNT(*) FILTER (WHERE ce.traffic_type = 'SUSPICIOUS') AS suspicious,
                       COUNT(*) FILTER (WHERE ce.traffic_type NOT IN ('LIKELY_HUMAN','BOT')) AS unknown
                FROM (SELECT ce.visitor_hash, ce.traffic_type, COUNT(*) OVER (PARTITION BY ce.visitor_hash) AS visits
                      FROM click_events ce JOIN urls u ON u.id = ce.link_id
                      WHERE u.user_id = ? AND ce.clicked_at >= ? AND ce.clicked_at < ?""" + filter + ") ce",
                args, (rs, row) -> new AnalyticsOverviewResponse(rs.getLong("total"), rs.getLong("human"),
                        rs.getLong("visitors"), rs.getLong("returning_count"), rs.getLong("bots"), rs.getLong("suspicious"), rs.getLong("unknown"),
                        range.from(), range.to(), OffsetDateTime.now(ZoneOffset.UTC).toString()));
    }

    public List<AnalyticsPointResponse> timeline(long userId, AnalyticsRange range, Long linkId, String granularity) {
        String bucket = switch (granularity == null ? "day" : granularity) {
            case "hour" -> "hour";
            case "week" -> "week";
            case "month" -> "month";
            default -> "day";
        };
        String filter = linkFilter(linkId);
        Object[] args = args(userId, range, linkId);
        List<AnalyticsPointResponse> points = jdbcTemplate.query("""
                SELECT date_trunc(?, ce.clicked_at AT TIME ZONE 'UTC') AS bucket,
                       COUNT(*) AS total,
                       COUNT(*) FILTER (WHERE ce.traffic_type = 'LIKELY_HUMAN') AS human,
                       COUNT(*) FILTER (WHERE ce.traffic_type = 'BOT') AS bot,
                       COUNT(*) FILTER (WHERE ce.traffic_type = 'SUSPICIOUS') AS suspicious,
                       COUNT(*) FILTER (WHERE ce.traffic_type NOT IN ('LIKELY_HUMAN','BOT')) AS unknown
                FROM click_events ce JOIN urls u ON u.id = ce.link_id
                WHERE u.user_id = ? AND ce.clicked_at >= ? AND ce.clicked_at < ?""" + filter
                + " GROUP BY bucket ORDER BY bucket", (rs, row) -> new AnalyticsPointResponse(
                        rs.getTimestamp("bucket").toLocalDateTime().toString(), rs.getLong("total"), rs.getLong("human"),
                        rs.getLong("bot"), rs.getLong("suspicious"), rs.getLong("unknown")),
                prepend(bucket, args));
        Map<String, AnalyticsPointResponse> byBucket = new LinkedHashMap<>();
        points.forEach(point -> byBucket.put(point.bucket(), point));
        if (!"day".equals(bucket)) return points;
        java.time.temporal.TemporalAmount step = switch (bucket) {
            case "hour" -> java.time.Duration.ofHours(1);
            case "week" -> java.time.Period.ofWeeks(1);
            case "month" -> java.time.Period.ofMonths(1);
            default -> java.time.Period.ofDays(1);
        };
        java.time.LocalDateTime cursor = range.start().toLocalDateTime();
        java.time.LocalDateTime end = range.end().toLocalDateTime();
        while (cursor.isBefore(end)) {
            String key = cursor.toString();
            byBucket.putIfAbsent(key, new AnalyticsPointResponse(key, 0, 0, 0, 0, 0));
            cursor = cursor.plus(step);
        }
        return byBucket.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(Map.Entry::getValue).toList();
    }

    public List<AnalyticsBreakdownResponse> breakdown(long userId, AnalyticsRange range, Long linkId, String type) {
        String expression = switch (type) {
            case "models" -> "COALESCE(ce.navigation_headers ->> '_deviceModel', 'Unknown')";
            case "sources" -> "ce.traffic_source";
            case "devices" -> "ce.device_type";
            case "browsers" -> "ce.browser";
            case "operating-systems" -> "ce.operating_system";
            case "locations" -> "COALESCE(NULLIF(ce.country_name, ''), 'Unknown')";
            case "referrers" -> "COALESCE(NULLIF(ce.referrer_domain, ''), 'Direct / unknown')";
            case "traffic-types" -> "CASE WHEN ce.traffic_type IN ('BOT','LIKELY_HUMAN') THEN ce.traffic_type ELSE 'UNKNOWN' END";
            case "bot-categories" -> "COALESCE(ce.bot_name, 'Unspecified')";
            case "bot-reasons" -> "COALESCE(NULLIF(ce.detection_reasons, ''), 'Unavailable')";
            default -> throw new InvalidAnalyticsRangeException("Unsupported analytics breakdown");
        };
        String filter = linkFilter(linkId) + (type.startsWith("bot-") ? " AND ce.traffic_type = 'BOT'" : "");
        return jdbcTemplate.query("SELECT " + expression + " AS label, COUNT(*) AS count"
                        + " FROM click_events ce JOIN urls u ON u.id = ce.link_id"
                        + " WHERE u.user_id = ? AND ce.clicked_at >= ? AND ce.clicked_at < ?" + filter
                        + " GROUP BY label ORDER BY count DESC, label LIMIT 50",
                (rs, row) -> new AnalyticsBreakdownResponse(rs.getString("label"), rs.getLong("count")),
                args(userId, range, linkId));
    }

    public List<TopLinkAnalyticsResponse> topLinks(long userId, AnalyticsRange range, int limit) {
        int safeLimit = Math.min(Math.max(1, limit), 50);
        return jdbcTemplate.query("""
                SELECT u.id, u.short_code, u.original_url, COUNT(ce.id) AS total,
                       COUNT(DISTINCT ce.visitor_hash) FILTER (WHERE ce.visitor_hash <> 'unknown') AS visitors
                FROM urls u LEFT JOIN click_events ce ON ce.link_id = u.id AND ce.clicked_at >= ? AND ce.clicked_at < ?
                WHERE u.user_id = ?
                GROUP BY u.id, u.short_code, u.original_url
                ORDER BY total DESC, u.created_at DESC LIMIT ?
                """, (rs, row) -> new TopLinkAnalyticsResponse(rs.getLong("id"), rs.getString("short_code"),
                        rs.getString("original_url"), rs.getLong("total"), rs.getLong("visitors")),
                range.start(), range.end(), userId, safeLimit);
    }

    public LinkAnalyticsResponse link(long userId, long linkId, AnalyticsRange range) {
        Long owned = jdbcTemplate.query("SELECT id FROM urls WHERE id = ? AND user_id = ?", (rs, row) -> rs.getLong(1), linkId, userId)
                .stream().findFirst().orElse(null);
        if (owned == null) throw new AnalyticsLinkNotFoundException();
        return new LinkAnalyticsResponse(overview(userId, range, linkId), timeline(userId, range, linkId, "day"),
                breakdown(userId, range, linkId, "devices"), breakdown(userId, range, linkId, "browsers"),
                breakdown(userId, range, linkId, "operating-systems"), breakdown(userId, range, linkId, "locations"),
                breakdown(userId, range, linkId, "referrers"), breakdown(userId, range, linkId, "traffic-types"));
    }

    public String export(long userId, AnalyticsRange range, Long linkId) {
        String filter = linkFilter(linkId);
        List<String[]> rows = jdbcTemplate.query("""
                SELECT ce.clicked_at, ce.short_code, ce.traffic_type, ce.device_type, ce.browser,
                       ce.operating_system, COALESCE(ce.country_name, 'Unknown'), COALESCE(ce.referrer_domain, 'Direct / unknown')
                FROM click_events ce JOIN urls u ON u.id = ce.link_id
                WHERE u.user_id = ? AND ce.clicked_at >= ? AND ce.clicked_at < ?""" + filter
                + " ORDER BY ce.clicked_at DESC LIMIT 100000", (rs, row) -> new String[]{
                        rs.getTimestamp(1).toInstant().toString(), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8)}, args(userId, range, linkId));
        StringBuilder csv = new StringBuilder("clicked_at,short_code,traffic_type,device,browser,operating_system,country,referrer_domain\n");
        rows.forEach(values -> { for (int i = 0; i < values.length; i++) { if (i > 0) csv.append(','); csv.append(csv(values[i])); } csv.append('\n'); });
        return csv.toString();
    }

    private Object[] args(long userId, AnalyticsRange range, Long linkId) {
        if (linkId == null) return new Object[]{userId, range.start(), range.end()};
        return new Object[]{userId, range.start(), range.end(), linkId};
    }

    private Object[] prepend(String value, Object[] args) {
        Object[] result = new Object[args.length + 1];
        result[0] = value;
        System.arraycopy(args, 0, result, 1, args.length);
        return result;
    }

    private String linkFilter(Long linkId) { return linkId == null ? "" : " AND ce.link_id = ?"; }

    private LocalDate parseDate(String value, LocalDate fallback) {
        if (value == null || value.isBlank()) return fallback;
        try { return LocalDate.parse(value); }
        catch (DateTimeParseException exception) { throw new InvalidAnalyticsRangeException("Dates must use YYYY-MM-DD"); }
    }

    private String csv(String value) {
        String safe = value == null ? "" : value;
        if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) safe = "'" + safe;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    public record AnalyticsRange(LocalDate from, LocalDate to, OffsetDateTime start, OffsetDateTime end) { }
}

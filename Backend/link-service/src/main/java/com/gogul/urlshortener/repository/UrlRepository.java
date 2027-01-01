package com.gogul.urlshortener.repository;

import com.gogul.urlshortener.model.UrlRecord;
import com.gogul.urlshortener.model.LinkListRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class UrlRepository {

    private static final String INSERT_URL = """
            INSERT INTO urls (id, original_url, short_code, user_id)
            VALUES (?, ?, ?, ?)
            RETURNING id, original_url, short_code, created_at, user_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public UrlRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void lockRequest(long userId, String key) {
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(hashtextextended(?, ?))",
                rs -> { }, key, userId);
    }

    public UrlRecord saveControlled(long id, String destination, String code, long owner,
            java.time.OffsetDateTime expiry, String hash) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO urls(id,original_url,short_code,user_id,expires_at,password_hash)
            VALUES(?,?,?,?,?,?) RETURNING id,original_url,short_code,created_at,user_id
            """, (rs,n) -> mapUrl(rs), id,destination,code,owner,expiry,hash);
    }

    public UrlRecord save(long id, String originalUrl, String shortCode, long userId) {
        return jdbcTemplate.queryForObject(
                INSERT_URL,
                (resultSet, rowNumber) -> new UrlRecord(
                        resultSet.getLong("id"),
                        resultSet.getString("original_url"),
                        resultSet.getString("short_code"),
                        resultSet.getObject("created_at", java.time.OffsetDateTime.class),
                        resultSet.getObject("user_id", Long.class)),
                id,
                originalUrl,
                shortCode,
                userId);
    }

    public List<UrlRecord> findByUserId(long userId) {
        return jdbcTemplate.query(
                "SELECT id, original_url, short_code, created_at, user_id FROM urls WHERE deleted_at IS NULL AND user_id = ? ORDER BY created_at DESC",
                (resultSet, rowNumber) -> mapUrl(resultSet),
                userId);
    }

    public List<UrlRecord> findByUserId(long userId, String search, String sort, int limit, int offset) {
        String orderBy = switch (sort) {
            case "oldest" -> "created_at ASC, id ASC";
            default -> "created_at DESC, id DESC";
        };
        String searchClause = search == null || search.isBlank()
                ? ""
                : " AND (LOWER(original_url) LIKE ? ESCAPE '\\' OR LOWER(short_code) LIKE ? ESCAPE '\\')";
        String sql = "SELECT id, original_url, short_code, created_at, user_id FROM urls"
                + " WHERE deleted_at IS NULL AND user_id = ?" + searchClause + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?";
        String searchPattern = search == null || search.isBlank() ? null : "%" + escapeLike(search.trim().toLowerCase()) + "%";
        if (searchPattern == null) {
            return jdbcTemplate.query(sql, (resultSet, rowNumber) -> mapUrl(resultSet), userId, limit, offset);
        }
        return jdbcTemplate.query(sql, (resultSet, rowNumber) -> mapUrl(resultSet),
                userId, searchPattern, searchPattern, limit, offset);
    }

    public List<LinkListRecord> findPageByUserId(long userId, String search, String sort, int limit, int offset) {
        String orderBy = "oldest".equals(sort) ? "u.created_at ASC, u.id ASC" : "u.created_at DESC, u.id DESC";
        String searchClause = search == null || search.isBlank()
                ? ""
                : " AND (LOWER(u.original_url) LIKE ? ESCAPE '\\' OR LOWER(u.short_code) LIKE ? ESCAPE '\\')";
        String sql = """
                SELECT u.id, u.original_url, u.short_code, u.created_at, u.user_id,
                       (SELECT COUNT(*) FROM link_click_receipts ce WHERE ce.link_id=u.id) AS total_clicks,
                       (SELECT COUNT(DISTINCT ce.visitor_hash) FROM link_click_receipts ce
                        WHERE ce.link_id=u.id AND ce.visitor_hash <> 'unknown') AS unique_visitors
                FROM urls u
                WHERE u.deleted_at IS NULL AND u.user_id = ?
                """ + searchClause
                + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?";
        String searchPattern = search == null || search.isBlank() ? null : "%" + escapeLike(search.trim().toLowerCase()) + "%";
        var mapper = (org.springframework.jdbc.core.RowMapper<LinkListRecord>) (resultSet, rowNumber) -> new LinkListRecord(
                resultSet.getLong("id"), resultSet.getString("original_url"), resultSet.getString("short_code"),
                resultSet.getObject("created_at", java.time.OffsetDateTime.class), resultSet.getObject("user_id", Long.class),
                resultSet.getLong("total_clicks"), resultSet.getLong("unique_visitors"));
        if (searchPattern == null) return jdbcTemplate.query(sql, mapper, userId, limit, offset);
        return jdbcTemplate.query(sql, mapper, userId, searchPattern, searchPattern, limit, offset);
    }

    public long countByUserId(long userId, String search) {
        String searchClause = search == null || search.isBlank()
                ? ""
                : " AND (LOWER(original_url) LIKE ? ESCAPE '\\' OR LOWER(short_code) LIKE ? ESCAPE '\\')";
        String sql = "SELECT COUNT(*) FROM urls WHERE deleted_at IS NULL AND user_id = ?" + searchClause;
        String searchPattern = search == null || search.isBlank() ? null : "%" + escapeLike(search.trim().toLowerCase()) + "%";
        if (searchPattern == null) return jdbcTemplate.queryForObject(sql, Long.class, userId);
        return jdbcTemplate.queryForObject(sql, Long.class, userId, searchPattern, searchPattern);
    }

    public Optional<UrlRecord> findById(long id) {
        return jdbcTemplate.query(
                        "SELECT id, original_url, short_code, created_at, user_id FROM urls WHERE deleted_at IS NULL AND id = ?",
                        (resultSet, rowNumber) -> mapUrl(resultSet),
                        id)
                .stream()
                .findFirst();
    }

    public Optional<UrlRecord> findByShortCode(String shortCode) {
        return jdbcTemplate.query(
                        "SELECT id, original_url, short_code, created_at, user_id FROM urls WHERE short_code = ?",
                        (resultSet, rowNumber) -> mapUrl(resultSet),
                        shortCode)
                .stream()
                .findFirst();
    }

    public long change(long owner,String code,String destination) {
        return jdbcTemplate.query("""
                UPDATE urls SET original_url=coalesce(?::text,original_url),
                    deleted_at=CASE WHEN ?::text IS NULL THEN now() END, revision=revision+1
                WHERE user_id=? AND short_code=? AND deleted_at IS NULL
                RETURNING revision-1
                """, (rs,n)->rs.getLong(1),destination,destination,owner,code)
                .stream().findFirst().orElseThrow(()->new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
    }

    public void deleteById(long id) {
        jdbcTemplate.update("DELETE FROM urls WHERE id = ?", id);
    }

    private UrlRecord mapUrl(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new UrlRecord(
                resultSet.getLong("id"),
                resultSet.getString("original_url"),
                resultSet.getString("short_code"),
                resultSet.getObject("created_at", java.time.OffsetDateTime.class),
                resultSet.getObject("user_id", Long.class));
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

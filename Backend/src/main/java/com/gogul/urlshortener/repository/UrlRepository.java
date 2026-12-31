package com.gogul.urlshortener.repository;

import com.gogul.urlshortener.model.UrlRecord;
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
                "SELECT id, original_url, short_code, created_at, user_id FROM urls WHERE user_id = ? ORDER BY created_at DESC",
                (resultSet, rowNumber) -> mapUrl(resultSet),
                userId);
    }

    public Optional<UrlRecord> findById(long id) {
        return jdbcTemplate.query(
                        "SELECT id, original_url, short_code, created_at, user_id FROM urls WHERE id = ?",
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
}

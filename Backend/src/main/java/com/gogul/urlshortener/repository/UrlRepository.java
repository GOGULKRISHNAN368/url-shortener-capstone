package com.gogul.urlshortener.repository;

import com.gogul.urlshortener.model.UrlRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UrlRepository {

    private static final String INSERT_URL = """
            INSERT INTO urls (id, original_url, short_code)
            VALUES (?, ?, ?)
            RETURNING id, original_url, short_code, created_at
            """;

    private final JdbcTemplate jdbcTemplate;

    public UrlRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UrlRecord save(long id, String originalUrl, String shortCode) {
        return jdbcTemplate.queryForObject(
                INSERT_URL,
                (resultSet, rowNumber) -> new UrlRecord(
                        resultSet.getLong("id"),
                        resultSet.getString("original_url"),
                        resultSet.getString("short_code"),
                        resultSet.getObject("created_at", java.time.OffsetDateTime.class)),
                id,
                originalUrl,
                shortCode);
    }
}

package com.gogul.urlshortener.repository;

import com.gogul.urlshortener.model.UrlRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class UrlRepository {

    private final JdbcTemplate jdbcTemplate;

    public UrlRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<UrlRecord> findByShortCode(String shortCode) {
        return jdbcTemplate.query(
                        "SELECT id, original_url, short_code, created_at, user_id, expires_at, locked FROM redirect_access.urls WHERE short_code = ?",
                        (resultSet, rowNumber) -> mapUrl(resultSet),
                        shortCode)
                .stream()
                .findFirst();
    }

    public long revision(String code) {
        return jdbcTemplate.query("SELECT revision FROM redirect_access.urls WHERE short_code=?",
                (rs,n)->rs.getLong(1),code).stream().findFirst().orElse(0L);
    }

    public String passwordHash(long id) {
        return jdbcTemplate.queryForObject("SELECT password_hash FROM passwords WHERE id=?",String.class,id);
    }

    private UrlRecord mapUrl(java.sql.ResultSet resultSet) throws java.sql.SQLException {
        return new UrlRecord(
                resultSet.getLong("id"),
                resultSet.getString("original_url"),
                resultSet.getString("short_code"),
                resultSet.getObject("created_at", java.time.OffsetDateTime.class),
                resultSet.getObject("user_id", Long.class),
                resultSet.getObject("expires_at", java.time.OffsetDateTime.class),
                resultSet.getBoolean("locked"));
    }

}

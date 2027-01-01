package com.gogul.urlshortener.repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LinkCreationRequestRepository {

    public record RequestRecord(long userId, String idempotencyKey, String destinationUrl, long urlId, OffsetDateTime createdAt) {
    }

    private final JdbcTemplate jdbcTemplate;

    public LinkCreationRequestRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<RequestRecord> find(long userId, String idempotencyKey) {
        return jdbcTemplate.query(
                        "SELECT user_id, idempotency_key, destination_url, url_id, created_at FROM link_creation_requests WHERE user_id = ? AND idempotency_key = ?",
                        (resultSet, rowNumber) -> new RequestRecord(
                                resultSet.getLong("user_id"),
                                resultSet.getString("idempotency_key"),
                                resultSet.getString("destination_url"),
                                resultSet.getLong("url_id"),
                                resultSet.getObject("created_at", OffsetDateTime.class)),
                        userId,
                        idempotencyKey)
                .stream()
                .findFirst();
    }

    public void save(long userId, String idempotencyKey, String destinationUrl, long urlId) {
        jdbcTemplate.update(
                "INSERT INTO link_creation_requests (user_id, idempotency_key, destination_url, url_id) VALUES (?, ?, ?, ?)",
                userId,
                idempotencyKey,
                destinationUrl,
                urlId);
    }
}

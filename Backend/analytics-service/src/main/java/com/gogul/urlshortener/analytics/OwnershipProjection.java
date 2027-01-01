package com.gogul.urlshortener.analytics;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OwnershipProjection {
    public record Change(UUID eventId,int schemaVersion,String type,long revision,long id,
                         Long userId,String shortCode,String originalUrl,OffsetDateTime createdAt,OffsetDateTime occurredAt) {}
    private final JdbcTemplate db;

    public OwnershipProjection(JdbcTemplate db) { this.db=db; }

    @Transactional
    @KafkaListener(topics="shortly-link-events", groupId="shortly-ownership",
        properties="spring.json.value.default.type=com.gogul.urlshortener.analytics.OwnershipProjection$Change")
    public void apply(Change e) {
        if (e.schemaVersion()!=1 || e.revision()<1 || e.eventId()==null || e.occurredAt()==null)
            throw new IllegalArgumentException("Invalid lifecycle envelope");
        Long owner=switch(e.type()) {
            case "LinkDeleted" -> null;
            case "LinkCreated","LinkUpdated" -> e.userId();
            default -> throw new IllegalArgumentException("Unknown link event");
        };
        db.update("""
            INSERT INTO urls(id,user_id,short_code,original_url,created_at,revision) VALUES(?,?,?,?,?,?)
            ON CONFLICT(id) DO UPDATE SET user_id=excluded.user_id,short_code=excluded.short_code,
            original_url=excluded.original_url,revision=excluded.revision
            WHERE urls.revision < excluded.revision
            """,e.id(),owner,e.shortCode(),e.originalUrl(),e.createdAt(),e.revision());
    }
}

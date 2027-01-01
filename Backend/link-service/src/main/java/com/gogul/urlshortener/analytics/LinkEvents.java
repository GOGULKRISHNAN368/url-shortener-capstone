package com.gogul.urlshortener.analytics;

import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
public class LinkEvents {
    private final JdbcTemplate db;
    private final KafkaTemplate<String,Object> kafka;
    private final ObjectMapper mapper;

    public LinkEvents(JdbcTemplate db, KafkaTemplate<String,Object> kafka, ObjectMapper mapper) {
        this.db=db;
        this.kafka=kafka;
        this.mapper=mapper;
    }

    @Scheduled(fixedDelay=500)
    @Transactional(rollbackFor=Exception.class)
    public void publish() throws Exception {
        var batch=db.queryForList("SELECT payload::text FROM link_outbox WHERE sent_at IS NULL ORDER BY revision LIMIT 32 FOR UPDATE SKIP LOCKED",String.class);
        for (String json:batch) {
            var event=mapper.readTree(json);
            kafka.send("shortly-link-events",event.get("id").asText(),event).get(5,TimeUnit.SECONDS);
            db.update("UPDATE link_outbox SET sent_at=now() WHERE revision=?",event.get("revision").longValue());
        }
    }

    @KafkaListener(topics="shortly-click-events",groupId="shortly-link-counts")
    @Transactional
    public void count(ClickEvent event) {
        if (event.schemaVersion()!=1 || !"GET".equals(event.requestMethod())) return;
        db.update("INSERT INTO link_click_receipts VALUES(?,?,?) ON CONFLICT DO NOTHING",
                event.eventId(),event.linkId(),event.visitorHash());
    }
}

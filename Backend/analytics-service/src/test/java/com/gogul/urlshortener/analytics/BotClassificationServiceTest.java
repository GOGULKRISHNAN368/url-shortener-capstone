package com.gogul.urlshortener.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

class BotClassificationServiceTest {
    static BotPolicy defaults() {
        return new org.springframework.boot.context.properties.bind.Binder(
            new org.springframework.boot.context.properties.source.MapConfigurationPropertySource())
            .bindOrCreate("app.analytics.bot", BotPolicy.class);
    }

    @Test
    void classifiesKnownRobotWithoutTreatingItAsHuman() {
        VisitorHistory history = mock(VisitorHistory.class);
        BotClassificationService service = new BotClassificationService(
                history, defaults(), new AnalyticsMetrics(new SimpleMeterRegistry()));
        ClickEvent event = new ClickEvent(UUID.randomUUID(), 1, 1L, "abc", OffsetDateTime.now(ZoneOffset.UTC),
                "GET", "Googlebot/2.1", null, Map.of(), "unknown", null, null, null, null);

        org.mockito.Mockito.when(history.observe(event)).thenReturn(VisitorHistory.Snapshot.EMPTY);
        AnalyticsClassification result = service.classify(event,
                new DeviceInfo("Robot", "Googlebot", "2.1", "Unknown", "Unknown", true, "Googlebot"));

        assertThat(result.trafficType()).isEqualTo("BOT");
        assertThat(result.botScore()).isGreaterThanOrEqualTo(70);
        assertThat(result.reasons()).contains("crawler");
    }
}

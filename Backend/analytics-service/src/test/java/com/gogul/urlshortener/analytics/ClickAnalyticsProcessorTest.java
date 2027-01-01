package com.gogul.urlshortener.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

class ClickAnalyticsProcessorTest {

    @Test
    void writesNumericDailyAggregateCounters() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        DeviceDetectionService deviceDetectionService = mock(DeviceDetectionService.class);
        BotClassificationService botClassificationService = mock(BotClassificationService.class);
        AnalyticsMetrics metrics = new AnalyticsMetrics(new SimpleMeterRegistry());
        DeviceInfo device = new DeviceInfo("Desktop", "Chrome", "159", "Windows", "11", false, null);
        AnalyticsClassification classification = new AnalyticsClassification(
                "LIKELY_HUMAN", 0, null, "test", "browser-like");

        when(jdbcTemplate.update(anyString(), any(Object[].class))).thenReturn(1);
        when(deviceDetectionService.detect("Mozilla/5.0")).thenReturn(device);
        when(botClassificationService.classify(any(ClickEvent.class), any(DeviceInfo.class))).thenReturn(classification);

        ClickAnalyticsProcessor processor = new ClickAnalyticsProcessor(
                jdbcTemplate, deviceDetectionService, botClassificationService, metrics, new ObjectMapper(),
                new org.springframework.transaction.support.TransactionTemplate(mock(org.springframework.transaction.PlatformTransactionManager.class)));
        ClickEvent event = new ClickEvent(
                UUID.randomUUID(), 1, 12404988081868800L, "UOwLQjwrK",
                OffsetDateTime.of(2026, 12, 31, 12, 0, 0, 0, ZoneOffset.UTC),
                "GET", "Mozilla/5.0", null, Map.of(), "visitor", null, null, null, null);

        processor.consume(event);

        ArgumentCaptor<Object[]> arguments = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate, org.mockito.Mockito.times(3)).update(anyString(), arguments.capture());
        Object[] aggregateArguments = arguments.getAllValues().get(2);
        assertThat(aggregateArguments[2]).isEqualTo(1L);
        assertThat(aggregateArguments[3]).isEqualTo(0L);
        assertThat(aggregateArguments[4]).isEqualTo(0L);
        assertThat(aggregateArguments[5]).isEqualTo(0L);
    }
}

package com.gogul.urlshortener.analytics;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class ClickEventProducer {
    private static final Logger log = LoggerFactory.getLogger(ClickEventProducer.class);
    private final KafkaTemplate<String, ClickEvent> kafkaTemplate;
    private final AnalyticsMetrics metrics;
    private final String topic;
    private final boolean enabled;
    private final ExecutorService submissionExecutor;

    public ClickEventProducer(
            KafkaTemplate<String, ClickEvent> kafkaTemplate,
            AnalyticsMetrics metrics,
            @Value("${app.analytics.click-topic:shortly-click-events}") String topic,
            @Value("${app.analytics.enabled:true}") boolean enabled,
            @Value("${app.analytics.producer-queue-capacity:2048}") int queueCapacity,
            @Value("${app.analytics.producer-threads:2}") int threads) {
        this.kafkaTemplate = kafkaTemplate;
        this.metrics = metrics;
        this.topic = topic;
        this.enabled = enabled;
        int poolSize = Math.max(1, threads);
        this.submissionExecutor = new ThreadPoolExecutor(poolSize, poolSize, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(Math.max(1, queueCapacity)), new ThreadPoolExecutor.AbortPolicy());
    }

    public void submit(ClickEvent event) {
        if (!enabled) return;
        try {
            submissionExecutor.execute(() -> publish(event));
            metrics.submitted();
        } catch (RejectedExecutionException exception) {
            metrics.dropped();
            log.warn("Click analytics queue is full; event {} was dropped", event.eventId());
        }
    }

    private void publish(ClickEvent event) {
        try {
            // UUID keys distribute viral-link traffic; analytics does not require per-link Kafka ordering.
            kafkaTemplate.send(topic, event.eventId().toString(), event)
                    .whenComplete((result, exception) -> {
                        if (exception == null) metrics.publishSuccess();
                        else {
                            metrics.publishFailure();
                            log.warn("Click analytics event {} could not be published ({})", event.eventId(), exception.getClass().getSimpleName());
                        }
                    });
        } catch (RuntimeException exception) {
            metrics.publishFailure();
            log.warn("Click analytics producer rejected event {} ({})", event.eventId(), exception.getClass().getSimpleName());
        }
    }

    @PreDestroy
    public void shutdown() {
        submissionExecutor.shutdown();
        try { submissionExecutor.awaitTermination(2, TimeUnit.SECONDS); }
        catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
        submissionExecutor.shutdownNow();
    }
}

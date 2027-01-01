package com.gogul.urlshortener.analytics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class AnalyticsMetrics {
    private final Counter submitted;
    private final Counter publishSuccess;
    private final Counter publishFailure;
    private final Counter dropped;
    private final Counter processed;
    private final Counter processingFailures;
    private final Counter duplicates;
    private final Counter deadLettered;
    private final Counter geolocationFailures;
    private final Counter behaviorFailures;
    private final Timer processingLatency;

    final MeterRegistry registry;
    public AnalyticsMetrics(MeterRegistry registry) {
        this.registry = registry;
        submitted = registry.counter("shortly.analytics.events.submitted");
        publishSuccess = registry.counter("shortly.analytics.kafka.publish.success");
        publishFailure = registry.counter("shortly.analytics.kafka.publish.failure");
        dropped = registry.counter("shortly.analytics.events.dropped");
        processed = registry.counter("shortly.analytics.events.processed");
        processingFailures = registry.counter("shortly.analytics.events.processing_failures");
        duplicates = registry.counter("shortly.analytics.events.duplicates");
        deadLettered = registry.counter("shortly.analytics.events.dead_lettered");
        geolocationFailures = registry.counter("shortly.analytics.geolocation.failures");
        behaviorFailures = registry.counter("shortly.analytics.redis_behavior.failures");
        processingLatency = registry.timer("shortly.analytics.processing.latency");
    }

    public void submitted() { submitted.increment(); }
    public void publishSuccess() { publishSuccess.increment(); }
    public void publishFailure() { publishFailure.increment(); }
    public void dropped() { dropped.increment(); }
    public void processed() { processed.increment(); }
    public void processingFailure() { processingFailures.increment(); }
    public void duplicate() { duplicates.increment(); }
    public void deadLettered() { deadLettered.increment(); }
    public void geolocationFailure() { geolocationFailures.increment(); }
    public void behaviorFailure() { behaviorFailures.increment(); }
    public Timer.Sample startProcessing() { return Timer.start(); }
    public void stopProcessing(Timer.Sample sample) { if (sample != null) sample.stop(processingLatency); }
}

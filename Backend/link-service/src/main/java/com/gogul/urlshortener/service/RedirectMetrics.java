package com.gogul.urlshortener.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class RedirectMetrics {

    private final Counter requests;
    private final Counter redirects;
    private final Counter invalidCodes;
    private final Counter missingLinks;
    private final Counter cacheHits;
    private final Counter cacheMisses;
    private final Counter negativeHits;
    private final Counter redisFailures;
    private final Counter databaseQueries;
    private final Counter databaseFailures;
    private final Counter rateLimited;
    private final Counter lockContention;
    private final Counter corruptCacheEntries;
    private final Timer redirectLatency;
    private final Timer redisLatency;
    private final Timer databaseLatency;

    public RedirectMetrics(MeterRegistry registry) {
        requests = registry.counter("shortly.redirect.requests");
        redirects = registry.counter("shortly.redirect.success");
        invalidCodes = registry.counter("shortly.redirect.invalid_codes");
        missingLinks = registry.counter("shortly.redirect.missing_links");
        cacheHits = registry.counter("shortly.redirect.cache_hits");
        cacheMisses = registry.counter("shortly.redirect.cache_misses");
        negativeHits = registry.counter("shortly.redirect.negative_cache_hits");
        redisFailures = registry.counter("shortly.redirect.redis_failures");
        databaseQueries = registry.counter("shortly.redirect.database_queries");
        databaseFailures = registry.counter("shortly.redirect.database_failures");
        rateLimited = registry.counter("shortly.redirect.rate_limited");
        lockContention = registry.counter("shortly.redirect.lock_contention");
        corruptCacheEntries = registry.counter("shortly.redirect.corrupt_cache_entries");
        redirectLatency = registry.timer("shortly.redirect.latency");
        redisLatency = registry.timer("shortly.redirect.redis_latency");
        databaseLatency = registry.timer("shortly.redirect.database_latency");
    }

    public void request() { requests.increment(); }
    public void redirected() { redirects.increment(); }
    public void invalidCode() { invalidCodes.increment(); }
    public void missing() { missingLinks.increment(); }
    public void cacheHit() { cacheHits.increment(); }
    public void cacheMiss() { cacheMisses.increment(); }
    public void negativeHit() { negativeHits.increment(); }
    public void redisFailure() { redisFailures.increment(); }
    public void databaseQuery() { databaseQueries.increment(); }
    public void databaseFailure() { databaseFailures.increment(); }
    public void rateLimited() { rateLimited.increment(); }
    public void lockContention() { lockContention.increment(); }
    public void corruptCache() { corruptCacheEntries.increment(); }
    public Timer.Sample startRedirectTimer() { return Timer.start(); }
    public Timer.Sample startRedisTimer() { return Timer.start(); }
    public Timer.Sample startDatabaseTimer() { return Timer.start(); }
    public void stopRedirectTimer(Timer.Sample sample) { stop(sample, redirectLatency); }
    public void stopRedisTimer(Timer.Sample sample) { stop(sample, redisLatency); }
    public void stopDatabaseTimer(Timer.Sample sample) { stop(sample, databaseLatency); }

    private void stop(Timer.Sample sample, Timer timer) {
        if (sample != null) sample.stop(timer);
    }
}

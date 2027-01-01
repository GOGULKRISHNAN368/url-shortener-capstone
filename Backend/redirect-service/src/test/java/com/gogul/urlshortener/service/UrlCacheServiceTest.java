package com.gogul.urlshortener.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.gogul.urlshortener.model.CachedLink;
import com.gogul.urlshortener.model.UrlRecord;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

class UrlCacheServiceTest {

    private static final String PREFIX = "shortly:test:link:v1:";
    private static final String NEGATIVE_PREFIX = "shortly:test:link:missing:v1:";
    private static final String LOCK_PREFIX = "shortly:test:lock:link:v1:";
    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;
    private UrlCacheService cache;

    @BeforeAll
    static void connectToExistingRedis() {
        connectionFactory = new LettuceConnectionFactory("localhost", 6379);
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();
        try {
            assumeTrue("PONG".equals(redis.getConnectionFactory().getConnection().ping()));
        } catch (RuntimeException exception) {
            assumeTrue(false, "The existing local Redis service is not available");
        }
    }

    @AfterAll
    static void closeRedis() {
        if (connectionFactory != null) connectionFactory.destroy();
    }

    @BeforeEach
    void setUp() {
        deleteTestKeys();
        cache = new UrlCacheService(
                redis,
                new ObjectMapper().registerModule(new JavaTimeModule()),
                new DestinationUrlValidator("http://localhost:8080"),
                new RedirectMetrics(new SimpleMeterRegistry()),
                true, 300, 30, 0, 3000, 50, 4, 5, 1000,
                PREFIX, NEGATIVE_PREFIX, LOCK_PREFIX);
    }

    @Test
    void populatesPositiveCacheAndAvoidsDatabaseOnSecondLookup() {
        AtomicInteger queries = new AtomicInteger();
        CachedLink link = CachedLink.positive(new UrlRecord(7L, "https://example.com", "abc123", OffsetDateTime.now(ZoneOffset.UTC), null));

        assertThat(cache.resolve("abc123", () -> {
            queries.incrementAndGet();
            return Optional.of(link);
        })).contains(link);
        assertThat(cache.resolve("abc123", () -> {
            queries.incrementAndGet();
            return Optional.of(link);
        })).contains(link);

        assertThat(queries).hasValue(1);
        assertThat(redis.hasKey(PREFIX + "abc123")).isTrue();
        assertThat(redis.getExpire(PREFIX + "abc123")).isGreaterThan(0L);
    }

    @Test
    void negativeCacheAvoidsRepeatedDatabaseMisses() {
        AtomicInteger queries = new AtomicInteger();

        assertThat(cache.resolve("missing123", () -> {
            queries.incrementAndGet();
            return Optional.empty();
        })).isEmpty();
        assertThat(cache.resolve("missing123", () -> {
            queries.incrementAndGet();
            return Optional.empty();
        })).isEmpty();

        assertThat(queries).hasValue(1);
        assertThat(redis.hasKey(NEGATIVE_PREFIX + "missing123")).isTrue();
    }

    @Test
    void corruptedCacheFallsBackToDatabaseAndReplacesValue() {
        redis.opsForValue().set(PREFIX + "abc123", "not-json");
        CachedLink link = CachedLink.positive(new UrlRecord(7L, "https://example.com", "abc123", OffsetDateTime.now(ZoneOffset.UTC), null));

        assertThat(cache.resolve("abc123", () -> Optional.of(link))).contains(link);
        assertThat(redis.opsForValue().get(PREFIX + "abc123")).contains("example.com");
    }

    private void deleteTestKeys() {
        Set<String> keys = new HashSet<>();
        try (Cursor<String> cursor = redis.scan(ScanOptions.scanOptions().match("shortly:test:*").count(100).build())) {
            cursor.forEachRemaining(keys::add);
        }
        if (!keys.isEmpty()) redis.delete(keys);
    }
}

package com.gogul.urlshortener.service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gogul.urlshortener.exception.RedirectOverloadException;
import com.gogul.urlshortener.model.CachedLink;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import io.micrometer.core.instrument.Timer;

@Service
public class UrlCacheService {

    private static final Logger log = LoggerFactory.getLogger(UrlCacheService.class);
    private static final DefaultRedisScript<Long> RELEASE_LOCK_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
                return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final DestinationUrlValidator destinationValidator;
    private final RedirectMetrics metrics;
    private final boolean enabled;
    private final long positiveTtlSeconds;
    private final long negativeTtlSeconds;
    private final long jitterSeconds;
    private final long lockTtlMillis;
    private final long lockWaitMillis;
    private final Semaphore databaseSlots;
    private final String keyPrefix;
    private final String negativeKeyPrefix;
    private final String lockKeyPrefix;
    private final int failureThreshold;
    private final long circuitOpenMillis;
    private final AtomicInteger failures = new AtomicInteger();
    private final AtomicLong circuitOpenUntil = new AtomicLong();
    private final ConcurrentHashMap<String, CompletableFuture<Optional<CachedLink>>> localLoads = new ConcurrentHashMap<>();

    public UrlCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            DestinationUrlValidator destinationValidator,
            RedirectMetrics metrics,
            @Value("${app.link-cache.enabled:true}") boolean enabled,
            @Value("${app.link-cache.positive-ttl-seconds:300}") long positiveTtlSeconds,
            @Value("${app.link-cache.negative-ttl-seconds:30}") long negativeTtlSeconds,
            @Value("${app.link-cache.ttl-jitter-seconds:30}") long jitterSeconds,
            @Value("${app.link-cache.lock-ttl-ms:3000}") long lockTtlMillis,
            @Value("${app.link-cache.lock-wait-ms:200}") long lockWaitMillis,
            @Value("${app.link-cache.max-database-concurrency:64}") int maxDatabaseConcurrency,
            @Value("${app.link-cache.circuit-breaker-failure-threshold:5}") int failureThreshold,
            @Value("${app.link-cache.circuit-breaker-open-ms:5000}") long circuitOpenMillis,
            @Value("${app.link-cache.key-prefix:shortly:link:v1:}") String keyPrefix,
            @Value("${app.link-cache.negative-key-prefix:shortly:link:missing:v1:}") String negativeKeyPrefix,
            @Value("${app.link-cache.lock-key-prefix:shortly:lock:link:v1:}") String lockKeyPrefix) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.destinationValidator = destinationValidator;
        this.metrics = metrics;
        this.enabled = enabled;
        this.positiveTtlSeconds = Math.max(1, positiveTtlSeconds);
        this.negativeTtlSeconds = Math.max(1, negativeTtlSeconds);
        this.jitterSeconds = Math.max(0, jitterSeconds);
        this.lockTtlMillis = Math.max(100, lockTtlMillis);
        this.lockWaitMillis = Math.max(0, lockWaitMillis);
        this.databaseSlots = new Semaphore(Math.max(1, maxDatabaseConcurrency));
        this.failureThreshold = Math.max(1, failureThreshold);
        this.circuitOpenMillis = Math.max(100, circuitOpenMillis);
        this.keyPrefix = keyPrefix;
        this.negativeKeyPrefix = negativeKeyPrefix;
        this.lockKeyPrefix = lockKeyPrefix;
    }

    public Optional<CachedLink> resolve(
            String shortCode,
            Supplier<Optional<CachedLink>> databaseLookup) {
        if (!enabled || isCircuitOpen()) return loadWithLocalCoordination(shortCode, databaseLookup, false);

        CacheRead firstRead = read(shortCode);
        if (firstRead.isHit()) return Optional.of(firstRead.value());
        if (firstRead.isNegativeHit()) return Optional.empty();
        if (firstRead.isUnavailable()) return loadWithLocalCoordination(shortCode, databaseLookup, false);

        String lockToken = UUID.randomUUID().toString();
        LockResult lock = acquire(shortCode, lockToken);
        if (lock.unavailable()) return loadWithLocalCoordination(shortCode, databaseLookup, false);

        if (lock.acquired()) {
            try {
                CacheRead secondRead = read(shortCode);
                if (secondRead.isHit()) return Optional.of(secondRead.value());
                if (secondRead.isNegativeHit()) return Optional.empty();
                return loadWithLocalCoordination(shortCode, databaseLookup, true);
            } finally {
                release(shortCode, lockToken);
            }
        }

        metrics.lockContention();
        long deadline = System.currentTimeMillis() + lockWaitMillis;
        while (System.currentTimeMillis() < deadline) {
            CacheRead waitedRead = read(shortCode);
            if (waitedRead.isHit()) return Optional.of(waitedRead.value());
            if (waitedRead.isNegativeHit()) return Optional.empty();
            if (waitedRead.isUnavailable()) break;
            try {
                Thread.sleep(Math.min(25, Math.max(1, deadline - System.currentTimeMillis())));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return loadWithLocalCoordination(shortCode, databaseLookup, false);
    }

    public void invalidate(String shortCode) {
        if (!enabled) return;
        try {
            redisTemplate.delete(key(shortCode));
            redisTemplate.delete(negativeKey(shortCode));
            markRedisSuccess();
        } catch (DataAccessException exception) {
            markRedisFailure(exception);
        }
    }

    private Optional<CachedLink> loadWithLocalCoordination(
            String shortCode,
            Supplier<Optional<CachedLink>> databaseLookup,
            boolean populateCache) {
        CompletableFuture<Optional<CachedLink>> mine = new CompletableFuture<>();
        CompletableFuture<Optional<CachedLink>> existing = localLoads.putIfAbsent(shortCode, mine);
        if (existing != null) {
            try {
                return existing.get(Math.max(100, lockWaitMillis + 100), TimeUnit.MILLISECONDS);
            } catch (Exception ignored) {
                return loadFromDatabase(databaseLookup);
            }
        }

        try {
            Optional<CachedLink> result = loadFromDatabase(databaseLookup);
            if (populateCache || (enabled && !isCircuitOpen())) populate(result, shortCode);
            mine.complete(result);
            return result;
        } catch (RuntimeException exception) {
            mine.completeExceptionally(exception);
            throw exception;
        } finally {
            localLoads.remove(shortCode, mine);
        }
    }

    private Optional<CachedLink> loadFromDatabase(Supplier<Optional<CachedLink>> databaseLookup) {
        boolean acquired = false;
        Timer.Sample timer = metrics.startDatabaseTimer();
        try {
            acquired = databaseSlots.tryAcquire(100, TimeUnit.MILLISECONDS);
            if (!acquired) throw new RedirectOverloadException();
            metrics.databaseQuery();
            return databaseLookup.get();
        } catch (DataAccessException exception) {
            metrics.databaseFailure();
            throw exception;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RedirectOverloadException();
        } finally {
            if (acquired) databaseSlots.release();
            metrics.stopDatabaseTimer(timer);
        }
    }

    private CacheRead read(String shortCode) {
        Timer.Sample timer = metrics.startRedisTimer();
        try {
            String cached = redisTemplate.opsForValue().get(key(shortCode));
            if (cached != null) {
                CachedLink link = parse(cached);
                if (!link.isUsable() || link.negative()) return unusable(shortCode);
                destinationValidator.validateStored(link.originalUrl());
                markRedisSuccess();
                metrics.cacheHit();
                return CacheRead.hit(link);
            }
            String missing = redisTemplate.opsForValue().get(negativeKey(shortCode));
            if (missing != null) {
                CachedLink link = parse(missing);
                if (!link.isUsable() || !link.negative()) return unusable(shortCode);
                markRedisSuccess();
                metrics.negativeHit();
                return CacheRead.negativeHit();
            }
            markRedisSuccess();
            metrics.cacheMiss();
            return CacheRead.miss();
        } catch (DataAccessException exception) {
            markRedisFailure(exception);
            return CacheRead.unavailableRead();
        } catch (RuntimeException exception) {
            log.warn("Ignoring unusable URL cache entry", exception);
            metrics.corruptCache();
            safeDelete(shortCode);
            return CacheRead.miss();
        } finally {
            metrics.stopRedisTimer(timer);
        }
    }

    private CacheRead unusable(String shortCode) {
        metrics.corruptCache();
        safeDelete(shortCode);
        return CacheRead.miss();
    }

    private CachedLink parse(String value) {
        try {
            return objectMapper.readValue(value, CachedLink.class);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Malformed URL cache value", exception);
        }
    }

    private void populate(Optional<CachedLink> result, String shortCode) {
        try {
            if (result.isPresent()) {
                CachedLink link = result.get();
                destinationValidator.validateStored(link.originalUrl());
                redisTemplate.opsForValue().set(key(shortCode), objectMapper.writeValueAsString(link), ttl(positiveTtlSeconds));
            } else {
                redisTemplate.opsForValue().set(negativeKey(shortCode), objectMapper.writeValueAsString(CachedLink.missing()), ttl(negativeTtlSeconds));
            }
            markRedisSuccess();
        } catch (JsonProcessingException exception) {
            log.warn("Could not serialize URL cache entry", exception);
        } catch (DataAccessException exception) {
            markRedisFailure(exception);
        }
    }

    private LockResult acquire(String shortCode, String token) {
        try {
            boolean acquired = Boolean.TRUE.equals(redisTemplate.opsForValue()
                    .setIfAbsent(lockKey(shortCode), token, Duration.ofMillis(lockTtlMillis)));
            markRedisSuccess();
            return new LockResult(acquired, false);
        } catch (DataAccessException exception) {
            markRedisFailure(exception);
            return new LockResult(false, true);
        }
    }

    private void release(String shortCode, String token) {
        try {
            redisTemplate.execute(RELEASE_LOCK_SCRIPT, java.util.List.of(lockKey(shortCode)), token);
            markRedisSuccess();
        } catch (DataAccessException exception) {
            markRedisFailure(exception);
        }
    }

    private void safeDelete(String shortCode) {
        try {
            redisTemplate.delete(key(shortCode));
            redisTemplate.delete(negativeKey(shortCode));
        } catch (DataAccessException exception) {
            markRedisFailure(exception);
        }
    }

    private boolean isCircuitOpen() {
        return circuitOpenUntil.get() > System.currentTimeMillis();
    }

    private void markRedisFailure(Throwable exception) {
        metrics.redisFailure();
        if (failures.incrementAndGet() >= failureThreshold) {
            circuitOpenUntil.set(System.currentTimeMillis() + circuitOpenMillis);
        }
    }

    private void markRedisSuccess() {
        failures.set(0);
        circuitOpenUntil.set(0);
    }

    private Duration ttl(long baseSeconds) {
        long jitter = jitterSeconds == 0 ? 0 : ThreadLocalRandom.current().nextLong(jitterSeconds + 1);
        return Duration.ofSeconds(baseSeconds + jitter);
    }

    private String key(String shortCode) { return keyPrefix + shortCode; }
    private String negativeKey(String shortCode) { return negativeKeyPrefix + shortCode; }
    private String lockKey(String shortCode) { return lockKeyPrefix + shortCode; }

    private record LockResult(boolean acquired, boolean unavailable) { }

    private record CacheRead(State state, CachedLink value) {
        static CacheRead hit(CachedLink value) { return new CacheRead(State.HIT, value); }
        static CacheRead negativeHit() { return new CacheRead(State.NEGATIVE, null); }
        static CacheRead miss() { return new CacheRead(State.MISS, null); }
        static CacheRead unavailableRead() { return new CacheRead(State.UNAVAILABLE, null); }
        boolean isHit() { return state == State.HIT; }
        boolean isNegativeHit() { return state == State.NEGATIVE; }
        boolean isUnavailable() { return state == State.UNAVAILABLE; }
    }

    private enum State { HIT, NEGATIVE, MISS, UNAVAILABLE }
}

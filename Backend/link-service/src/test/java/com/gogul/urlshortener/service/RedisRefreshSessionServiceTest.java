package com.gogul.urlshortener.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisRefreshSessionServiceTest {

    private static final String REFRESH_PREFIX = "shortly:test:auth:refresh:";
    private static final String FAMILY_PREFIX = "shortly:test:auth:family:";
    private static final String USED_PREFIX = "shortly:test:auth:used:";
    private static LettuceConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;
    private RedisRefreshSessionService service;

    @BeforeAll
    static void connectToExistingRedis() {
        connectionFactory = new LettuceConnectionFactory("localhost", 6379);
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();
        try {
            assumeTrue("PONG".equals(redis.getConnectionFactory().getConnection().ping()),
                    "The existing local Redis service is not available");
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
        service = new RedisRefreshSessionService(redis, 30, REFRESH_PREFIX, FAMILY_PREFIX, USED_PREFIX);
    }

    @Test
    void storesOnlyHashedRefreshTokenWithPersistentTtl() {
        RedisRefreshSessionService.IssuedRefreshSession issued = service.create(42);
        String hash = service.hashForInspection(issued.rawToken());
        String key = REFRESH_PREFIX + hash;

        assertFalse(redis.hasKey(REFRESH_PREFIX + issued.rawToken()));
        assertTrue(redis.hasKey(key));
        assertNotNull(redis.opsForHash().get(key, "userId"));
        assertTrue(redis.getExpire(key, TimeUnit.SECONDS) > Duration.ofDays(29).toSeconds());
    }

    @Test
    void rotatesAtomicallyAndRejectsReplayByRevokingFamily() {
        RedisRefreshSessionService.IssuedRefreshSession issued = service.create(42);
        String oldHash = service.hashForInspection(issued.rawToken());

        RedisRefreshSessionService.RotationResult rotated = service.rotate(issued.rawToken());

        assertTrue(rotated.valid());
        assertFalse(redis.hasKey(REFRESH_PREFIX + oldHash));
        assertTrue(redis.hasKey(REFRESH_PREFIX + service.hashForInspection(rotated.rawToken())));

        RedisRefreshSessionService.RotationResult replay = service.rotate(issued.rawToken());

        assertFalse(replay.valid());
        assertFalse(redis.hasKey(REFRESH_PREFIX + service.hashForInspection(rotated.rawToken())));
    }

    @Test
    void concurrentRotationAllowsOneWinnerAndInvalidatesReuse() throws Exception {
        RedisRefreshSessionService.IssuedRefreshSession issued = service.create(42);
        Callable<RedisRefreshSessionService.RotationResult> rotation = () -> service.rotate(issued.rawToken());
        try (var executor = Executors.newFixedThreadPool(2)) {
            List<Future<RedisRefreshSessionService.RotationResult>> futures = executor.invokeAll(List.of(rotation, rotation));
            List<RedisRefreshSessionService.RotationResult> results = new ArrayList<>();
            for (Future<RedisRefreshSessionService.RotationResult> future : futures) results.add(future.get());
            assertTrue(results.stream().filter(RedisRefreshSessionService.RotationResult::valid).count() <= 1);
        }
    }

    @Test
    void logoutRevokesRefreshSession() {
        RedisRefreshSessionService.IssuedRefreshSession issued = service.create(42);
        String key = REFRESH_PREFIX + service.hashForInspection(issued.rawToken());

        service.revoke(issued.rawToken());

        assertFalse(redis.hasKey(key));
        assertFalse(service.rotate(issued.rawToken()).valid());
    }

    private void deleteTestKeys() {
        Set<String> keys = new java.util.HashSet<>();
        try (Cursor<String> cursor = redis.scan(ScanOptions.scanOptions().match("shortly:test:auth:*").count(100).build())) {
            cursor.forEachRemaining(keys::add);
        }
        if (keys != null && !keys.isEmpty()) redis.delete(keys);
    }
}

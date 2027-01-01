package com.gogul.urlshortener.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedirectRateLimiter {

    private static final DefaultRedisScript<Long> RATE_SCRIPT = new DefaultRedisScript<>("""
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return current
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final RedirectMetrics metrics;
    private final boolean enabled;
    private final long limit;
    private final String keyPrefix;
    private final ConcurrentHashMap<String, LocalWindow> localWindows = new ConcurrentHashMap<>();

    public RedirectRateLimiter(
            StringRedisTemplate redisTemplate,
            RedirectMetrics metrics,
            @Value("${app.redirect-rate-limit.enabled:true}") boolean enabled,
            @Value("${app.redirect-rate-limit.requests-per-minute:120}") long limit,
            @Value("${app.redirect-rate-limit.key-prefix:shortly:ratelimit:v1:}") String keyPrefix) {
        this.redisTemplate = redisTemplate;
        this.metrics = metrics;
        this.enabled = enabled;
        this.limit = Math.max(1, limit);
        this.keyPrefix = keyPrefix;
    }

    private volatile long retryAfter;

    public boolean allow(String remoteAddress) {
        if (!enabled) return true;
        String identity = hash(remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress);
        if (System.currentTimeMillis()<retryAfter) return localAllow(identity);
        try {
            Long count = redisTemplate.execute(RATE_SCRIPT, java.util.List.of(keyPrefix + identity), "60000");
            if (count == null) return localAllow(identity);
            return count <= limit;
        } catch (DataAccessException exception) {
            retryAfter=System.currentTimeMillis()+5000;
            metrics.redisFailure();
            return localAllow(identity);
        }
    }

    private boolean localAllow(String identity) {
        long now = System.currentTimeMillis();
        if (localWindows.size() > 10_000) localWindows.clear();
        LocalWindow window = localWindows.computeIfAbsent(identity, ignored -> new LocalWindow(now));
        synchronized (window) {
            if (now - window.startedAt >= 60_000) {
                window.startedAt = now;
                window.count = 0;
            }
            window.count++;
            return window.count <= limit;
        }
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private static final class LocalWindow {
        private long startedAt;
        private long count;
        private LocalWindow(long startedAt) { this.startedAt = startedAt; }
    }
}

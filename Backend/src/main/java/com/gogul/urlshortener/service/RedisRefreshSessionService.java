package com.gogul.urlshortener.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

import com.gogul.urlshortener.exception.RedisAuthenticationServiceUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedisRefreshSessionService {

    private static final String CREATED = "CREATED";
    private static final String ROTATED = "ROTATED";
    private static final String INVALID = "INVALID";
    private static final String EXPIRED = "EXPIRED";
    private static final String REPLAY = "REPLAY";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final DefaultRedisScript<String> CREATE_SCRIPT = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1],
                'userId', ARGV[1],
                'sessionId', ARGV[2],
                'familyId', ARGV[3],
                'familyKey', ARGV[4],
                'createdAt', ARGV[5],
                'expiresAt', ARGV[6])
            redis.call('PEXPIRE', KEYS[1], ARGV[7])
            redis.call('SADD', KEYS[2], ARGV[8])
            redis.call('PEXPIRE', KEYS[2], ARGV[7])
            return 'CREATED'
            """, String.class);

    private static final DefaultRedisScript<String> ROTATE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then
                local expiresAt = tonumber(redis.call('HGET', KEYS[1], 'expiresAt'))
                local familyId = redis.call('HGET', KEYS[1], 'familyId')
                if expiresAt == nil or expiresAt <= tonumber(ARGV[3]) then
                    redis.call('DEL', KEYS[1])
                    redis.call('SREM', KEYS[4], ARGV[1])
                    return 'EXPIRED'
                end

                local ttl = redis.call('PTTL', KEYS[1])
                if ttl <= 0 then return 'INVALID' end
                local userId = redis.call('HGET', KEYS[1], 'userId')
                local sessionId = redis.call('HGET', KEYS[1], 'sessionId')
                local createdAt = redis.call('HGET', KEYS[1], 'createdAt')

                redis.call('DEL', KEYS[1])
                redis.call('SREM', KEYS[4], ARGV[1])
                redis.call('SET', KEYS[3], KEYS[4], 'PX', ttl)
                redis.call('HSET', KEYS[2],
                    'userId', userId,
                    'sessionId', sessionId,
                    'familyId', familyId,
                    'familyKey', KEYS[4],
                    'createdAt', createdAt,
                    'expiresAt', expiresAt)
                redis.call('PEXPIRE', KEYS[2], ttl)
                redis.call('SADD', KEYS[4], ARGV[2])
                redis.call('PEXPIRE', KEYS[4], ttl)
                return table.concat({'ROTATED', userId, sessionId, familyId, createdAt, expiresAt}, '|')
            end

            local usedFamilyKey = redis.call('GET', KEYS[3])
            if usedFamilyKey then
                local activeTokenKeys = redis.call('SMEMBERS', KEYS[4])
                for _, tokenKey in ipairs(activeTokenKeys) do
                    redis.call('DEL', tokenKey)
                end
                redis.call('DEL', KEYS[4])
                return 'REPLAY'
            end
            return 'INVALID'
            """, String.class);

    private static final DefaultRedisScript<String> REVOKE_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[1]) == 1 then
                redis.call('DEL', KEYS[1])
                if KEYS[2] then
                    redis.call('SREM', KEYS[2], ARGV[1])
                    if redis.call('SCARD', KEYS[2]) == 0 then redis.call('DEL', KEYS[2]) end
                end
                return 'REVOKED'
            end
            return 'NOOP'
            """, String.class);

    private final StringRedisTemplate redisTemplate;
    private final long maxSessionDays;
    private final String refreshKeyPrefix;
    private final String familyKeyPrefix;
    private final String usedKeyPrefix;

    public RedisRefreshSessionService(
            StringRedisTemplate redisTemplate,
            @Value("${app.auth.refresh-session-max-days:30}") long maxSessionDays,
            @Value("${app.auth.refresh-key-prefix:shortly:auth:{refresh}:}") String refreshKeyPrefix,
            @Value("${app.auth.refresh-family-prefix:shortly:auth:{refresh}:family:}") String familyKeyPrefix,
            @Value("${app.auth.refresh-used-prefix:shortly:auth:{refresh}:used:}") String usedKeyPrefix) {
        this.redisTemplate = redisTemplate;
        this.maxSessionDays = Math.max(1, maxSessionDays);
        this.refreshKeyPrefix = refreshKeyPrefix;
        this.familyKeyPrefix = familyKeyPrefix;
        this.usedKeyPrefix = usedKeyPrefix;
    }

    public IssuedRefreshSession create(long userId) {
        Instant createdAt = Instant.now();
        Instant expiresAt = createdAt.plus(Duration.ofDays(maxSessionDays));
        String rawToken = generateToken();
        String tokenHash = hash(rawToken);
        String sessionId = UUID.randomUUID().toString();
        String familyId = UUID.randomUUID().toString();
        long ttlMillis = Math.max(1_000L, Duration.between(createdAt, expiresAt).toMillis());

        try {
            String result = redisTemplate.execute(
                    CREATE_SCRIPT,
                    java.util.List.of(refreshKey(tokenHash), familyKey(familyId)),
                    Long.toString(userId), sessionId, familyId,
                    familyKey(familyId), Long.toString(createdAt.toEpochMilli()),
                    Long.toString(expiresAt.toEpochMilli()), Long.toString(ttlMillis), refreshKey(tokenHash));
            if (!CREATED.equals(result)) throw new IllegalStateException("Redis did not create the refresh session");
            return new IssuedRefreshSession(rawToken, expiresAt);
        } catch (DataAccessException exception) {
            throw unavailable(exception);
        }
    }

    public RotationResult rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return RotationResult.invalid();
        String oldHash = hash(rawToken);
        String newRawToken = generateToken();
        String newHash = hash(newRawToken);
        try {
            String familyKey = familyKeyFor(oldHash);
            if (familyKey == null) return RotationResult.invalid();
            String result = redisTemplate.execute(
                    ROTATE_SCRIPT,
                    java.util.List.of(refreshKey(oldHash), refreshKey(newHash), usedKey(oldHash), familyKey),
                    refreshKey(oldHash), refreshKey(newHash), Long.toString(System.currentTimeMillis()));
            if (result == null || result.equals(INVALID) || result.equals(EXPIRED) || result.equals(REPLAY)) {
                return RotationResult.invalid();
            }
            String[] parts = result.split("\\|", -1);
            if (parts.length != 6 || !ROTATED.equals(parts[0])) return RotationResult.invalid();
            return new RotationResult(true, Long.parseLong(parts[1]), parts[3], newRawToken,
                    Instant.ofEpochMilli(Long.parseLong(parts[5])));
        } catch (DataAccessException exception) {
            throw unavailable(exception);
        }
    }

    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        String tokenHash = hash(rawToken);
        try {
            String familyKey = familyKeyFor(tokenHash);
            if (familyKey == null) return;
            redisTemplate.execute(
                    REVOKE_SCRIPT,
                    java.util.List.of(refreshKey(tokenHash), familyKey),
                    refreshKey(tokenHash));
        } catch (DataAccessException exception) {
            throw unavailable(exception);
        }
    }

    public void revokeFamily(String familyId) {
        if (familyId == null || familyId.isBlank()) return;
        try {
            String familyKey = familyKey(familyId);
            java.util.Set<String> tokenKeys = redisTemplate.opsForSet().members(familyKey);
            if (tokenKeys != null) {
                tokenKeys.forEach(redisTemplate::delete);
            }
            redisTemplate.delete(familyKey);
        } catch (DataAccessException exception) {
            throw unavailable(exception);
        }
    }

    public String hashForInspection(String rawToken) {
        return hash(rawToken);
    }

    private String refreshKey(String tokenHash) { return refreshKeyPrefix + tokenHash; }
    private String familyKey(String familyId) { return familyKeyPrefix + familyId; }
    private String usedKey(String tokenHash) { return usedKeyPrefix + tokenHash; }

    private String familyKeyFor(String tokenHash) {
        String tokenKey = refreshKey(tokenHash);
        String familyKey = redisTemplate.<String, String>opsForHash().get(tokenKey, "familyKey");
        return familyKey != null ? familyKey : redisTemplate.opsForValue().get(usedKey(tokenHash));
    }

    private String generateToken() {
        byte[] bytes = new byte[48];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private RedisAuthenticationServiceUnavailableException unavailable(Throwable cause) {
        return new RedisAuthenticationServiceUnavailableException(cause);
    }

    public record IssuedRefreshSession(String rawToken, Instant expiresAt) { }

    public record RotationResult(boolean valid, long userId, String familyId, String rawToken, Instant expiresAt) {
        public static RotationResult invalid() {
            return new RotationResult(false, 0, null, null, null);
        }
    }
}

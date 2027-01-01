package com.gogul.urlshortener.controller;

import com.gogul.urlshortener.service.LinkService;
import com.gogul.urlshortener.dto.*;
import java.security.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class IntegrationController {
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final LinkService links;
    private final SecureRandom rng = new SecureRandom();

    public IntegrationController(JdbcTemplate db, StringRedisTemplate redis, LinkService links) {
        this.db=db;
        this.redis=redis;
        this.links=links;
    }

    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @PostMapping("/api/links/keys")
    public ResponseEntity<Map<String,String>> issue(@AuthenticationPrincipal Jwt jwt, @RequestParam String scope) {
        if (!Set.of("links:create","links:read").contains(scope)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        byte[] bytes=new byte[32];
        rng.nextBytes(bytes);
        String secret="sk_"+HexFormat.of().formatHex(bytes);
        db.update("INSERT INTO integration_keys(owner_id,scope,digest) VALUES(?,?,?)",
                Long.parseLong(jwt.getSubject()),scope,digest(secret));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("key",secret));
    }

    @GetMapping("/api/links/keys")
    public List<Map<String,Object>> active(@AuthenticationPrincipal Jwt jwt) {
        return db.queryForList("SELECT id,scope,created_at FROM integration_keys WHERE owner_id=? AND revoked_at IS NULL ORDER BY id DESC",
                Long.parseLong(jwt.getSubject()));
    }

    @DeleteMapping("/api/links/keys/{id}")
    public void revoke(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        db.update("UPDATE integration_keys SET revoked_at=now() WHERE owner_id=? AND id=? AND revoked_at IS NULL",
                Long.parseLong(jwt.getSubject()),id);
    }

    // External endpoints have no cookie authority. Each request must supply its own scoped secret.
    private long authorize(String key, String scope) {
        if (key==null || !key.matches("sk_[a-f0-9]{64}")) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        String hash=digest(key);
        long owner=db.queryForList("SELECT owner_id FROM integration_keys WHERE digest=? AND scope=? AND revoked_at IS NULL",
                Long.class,hash,scope).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        String bucket="shortly:api:"+hash+":"+System.currentTimeMillis()/60000;
        Long used=redis.opsForValue().increment(bucket);
        if (Long.valueOf(1).equals(used)) redis.expire(bucket,Duration.ofMinutes(2));
        if (used==null || used>60) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
        return owner;
    }

    @GetMapping("/api/external/links")
    public LinkPageResponse list(@RequestHeader(name="X-Shortly-Key",required=false) String key,
                                 @RequestParam(defaultValue="0") int page) {
        return links.findLinksForUser(authorize(key,"links:read"),page,20,"","newest");
    }

    @PostMapping("/api/external/links")
    public CreateLinkResponse create(@RequestHeader(name="X-Shortly-Key",required=false) String key,
            @RequestHeader("Idempotency-Key") String requestId, @RequestBody CreateLinkRequest request) {
        long owner=authorize(key,"links:create");
        if (!requestId.matches("[A-Za-z0-9._~-]{16,128}")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return links.createLink(request.destinationUrl(),owner,requestId,request.alias(),request.expiresAt(),request.password());
    }
}

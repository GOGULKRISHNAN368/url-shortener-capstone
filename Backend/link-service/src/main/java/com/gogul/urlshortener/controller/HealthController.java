package com.gogul.urlshortener.controller;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/links/health")
public class HealthController {
    private final JdbcTemplate db;
    private final boolean enabled;
    public HealthController(JdbcTemplate db,@Value("${HEALTH_CHECKS_ENABLED:false}") boolean enabled) {
        this.db=db;
        this.enabled=enabled;
    }

    @GetMapping
    public Map<String,Object> list(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("enabled",enabled,"links",db.queryForList("""
            SELECT u.short_code,h.checked_at,h.outcome,h.status
            FROM link_health h JOIN urls u ON u.id=h.link_id WHERE u.deleted_at IS NULL AND u.user_id=?
            ORDER BY h.next_check LIMIT 100
            """,Long.parseLong(jwt.getSubject())));
    }

    @PutMapping("/{code}")
    public void schedule(@PathVariable String code,@AuthenticationPrincipal Jwt jwt) {
        if (!enabled) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        int changed=db.update("""
            INSERT INTO link_health(link_id)
            SELECT id FROM urls WHERE deleted_at IS NULL AND user_id=? AND short_code=? AND seeded_at IS NULL AND password_hash IS NULL
            ON CONFLICT(link_id) DO NOTHING
            """,Long.parseLong(jwt.getSubject()),code);
        if (changed==0) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }

    @DeleteMapping("/{code}")
    public void remove(@PathVariable String code,@AuthenticationPrincipal Jwt jwt) {
        db.update("DELETE FROM link_health USING urls WHERE link_id=urls.id AND user_id=? AND short_code=?",
                Long.parseLong(jwt.getSubject()),code);
    }
}

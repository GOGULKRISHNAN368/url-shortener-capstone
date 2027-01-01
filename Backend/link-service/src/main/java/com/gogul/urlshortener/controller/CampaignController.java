package com.gogul.urlshortener.controller;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/campaigns")
public class CampaignController {
    private final JdbcTemplate db;

    public CampaignController(JdbcTemplate db) { this.db = db; }

    @PostMapping
    public Map<String, Long> create(@AuthenticationPrincipal Jwt jwt, @RequestBody Map<String,String> input) {
        String name = Objects.toString(input.get("name"),"").strip();
        if (name.isEmpty() || name.length()>80) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var id = db.queryForObject("""
            INSERT INTO campaigns(owner_id,name) VALUES (?,?)
            ON CONFLICT(owner_id,name) DO UPDATE SET name=excluded.name RETURNING id
            """, Long.class, Long.parseLong(jwt.getSubject()), name);
        return Map.of("id",id);
    }

    @PutMapping("/{campaign}/links/{code}")
    public void assign(@AuthenticationPrincipal Jwt jwt, @PathVariable long campaign, @PathVariable String code) {
        int assigned = db.update("""
            INSERT INTO campaign_links(link_id,campaign_id)
            SELECT u.id,c.id FROM campaigns c JOIN urls u ON u.deleted_at IS NULL AND c.owner_id=u.user_id
            WHERE c.owner_id=? AND c.id=? AND u.short_code=?
            ON CONFLICT(link_id) DO UPDATE SET campaign_id=excluded.campaign_id
            """, Long.parseLong(jwt.getSubject()), campaign, code);
        if (assigned==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @GetMapping
    public List<Map<String,Object>> compare(@AuthenticationPrincipal Jwt jwt) {
        return db.queryForList("""
            SELECT c.id,c.name,count(distinct u.id) AS links,count(r.id) AS clicks,
                   count(distinct nullif(r.visitor_hash,'unknown')) AS visitors
            FROM campaigns c LEFT JOIN campaign_links m ON c.id=m.campaign_id
            LEFT JOIN urls u ON u.deleted_at IS NULL AND m.link_id=u.id AND c.owner_id=u.user_id
            LEFT JOIN link_click_receipts r ON u.id=r.link_id
            WHERE c.owner_id=? GROUP BY c.id ORDER BY c.name
            """,Long.parseLong(jwt.getSubject()));
    }

    @GetMapping("/{campaign}/links")
    public List<Map<String,Object>> members(@AuthenticationPrincipal Jwt jwt, @PathVariable long campaign,
                                            @RequestParam(defaultValue="0") int page) {
        return db.queryForList("""
            SELECT u.short_code, count(r.id) AS clicks FROM campaign_links m JOIN campaigns c ON c.id=m.campaign_id
            JOIN urls u ON u.deleted_at IS NULL AND u.id=m.link_id AND u.user_id=c.owner_id
            LEFT JOIN link_click_receipts r ON r.link_id=u.id
            WHERE c.owner_id=? AND c.id=? GROUP BY u.id ORDER BY u.id DESC LIMIT 50 OFFSET ?
            """,Long.parseLong(jwt.getSubject()),campaign, Math.max(page,0)*50L);
    }
}

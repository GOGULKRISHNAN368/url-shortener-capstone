package com.gogul.urlshortener.controller;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.net.URI;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/links/imports")
public class ImportController {
    private final JdbcTemplate db;
    public ImportController(JdbcTemplate db) { this.db=db; }

    static List<String> parse(String csv) {
        var lines=csv.replaceFirst("^\\uFEFF","").lines().toList();
        if (lines.size()<2 || lines.size()>501 || !"url".equalsIgnoreCase(lines.get(0).strip()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Expected url header and 1–500 rows");
        var urls=new ArrayList<String>();
        for(String line:lines.subList(1,lines.size())) {
            String url=line.strip();
            if (url.length()>=2 && url.startsWith("\"") && url.endsWith("\"")) url=url.substring(1,url.length()-1);
            else if (url.contains(",")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Quote URLs containing commas");
            try {
                URI uri=URI.create(url);
                if (url.length()>4096 || uri.getHost()==null || uri.getRawUserInfo()!=null ||
                    !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme())))
                    throw new IllegalArgumentException();
            } catch(IllegalArgumentException bad) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid URL at row "+(urls.size()+2));
            }
            urls.add(url);
        }
        return urls;
    }

    @Transactional
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String,UUID> upload(@AuthenticationPrincipal Jwt jwt,@RequestParam MultipartFile file,
                                  @RequestHeader("Idempotency-Key") UUID key) throws java.io.IOException {
        if (file.isEmpty() || file.getSize()>524288) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        var urls=parse(new String(file.getBytes(),StandardCharsets.UTF_8));
        long owner=Long.parseLong(jwt.getSubject());
        if (db.update("INSERT INTO imports(id,owner_id) VALUES(?,?) ON CONFLICT DO NOTHING",key,owner)==1) {
            db.batchUpdate("INSERT INTO import_rows(job,position,destination) VALUES(?,?,?)",
                    java.util.stream.IntStream.range(0,urls.size()).mapToObj(i->new Object[]{key,i+1,urls.get(i)}).toList());
        } else if (!db.queryForList("""
            SELECT destination FROM import_rows JOIN imports ON id=job WHERE id=? AND owner_id=? ORDER BY position
            """,String.class,key,owner).equals(urls)) throw new ResponseStatusException(HttpStatus.CONFLICT);
        return Map.of("id",key);
    }

    @GetMapping
    public List<Map<String,Object>> jobs(@AuthenticationPrincipal Jwt jwt) {
        return db.queryForList("""
            SELECT id,count(*) AS total,count(*) FILTER(WHERE state='done') AS done,
              count(*) FILTER(WHERE state='failed') AS failed
            FROM imports JOIN import_rows ON job=id WHERE owner_id=? GROUP BY id ORDER BY created_at DESC LIMIT 20
            """,Long.parseLong(jwt.getSubject()));
    }

    @GetMapping(value="/{job}/results",produces="text/csv")
    public ResponseEntity<String> results(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID job) {
        var rows=db.queryForList("""
            SELECT position,state,short_url FROM import_rows JOIN imports ON id=job
            WHERE job=? AND owner_id=? ORDER BY position
            """,job,Long.parseLong(jwt.getSubject()));
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var csv=new StringBuilder("row,status,short_url\r\n");
        for(var row:rows) {
            String url=Objects.toString(row.get("short_url"),"");
            if (!url.matches("https?://[^\\s\",]+")) url="";
            csv.append(row.get("position")).append(',').append(row.get("state")).append(',').append(url).append("\r\n");
        }
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename=shortly-results.csv")
                .cacheControl(CacheControl.noStore()).body(csv.toString());
    }
}

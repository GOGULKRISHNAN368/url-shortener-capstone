package com.gogul.urlshortener.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ImportWorker {
    private final JdbcTemplate db;
    private final LinkService links;
    public ImportWorker(JdbcTemplate db,LinkService links) {
        this.db=db;
        this.links=links;
    }

    // Lease one row at a time. A restart retries the same idempotent creation.
    @Scheduled(fixedDelay=500,scheduler="importScheduler")
    public void process() {
        var pending=db.queryForList("""
            WITH candidate AS (
              SELECT job,position,owner_id FROM import_rows JOIN imports ON job=id
              WHERE state='queued' OR (state='working' AND lease_until<now())
              ORDER BY created_at,position LIMIT 1 FOR UPDATE OF import_rows SKIP LOCKED
            )
            UPDATE import_rows r SET state='working',lease_until=now()+interval '90 seconds',attempts=attempts+1
            FROM candidate c WHERE r.job=c.job AND r.position=c.position
            RETURNING r.job,r.position,c.owner_id,r.destination,r.attempts
            """);
        for(var row:pending) {
            String state="done",result=null;
            try {
                result=links.createLink((String)row.get("destination"),(long)row.get("owner_id"),
                        "bulk-"+row.get("job")+"-"+row.get("position")).shortUrl();
            } catch(com.gogul.urlshortener.exception.UnsafeUrlException | com.gogul.urlshortener.exception.InvalidUrlException e) {
                state="failed";
            } catch(RuntimeException e) {
                state=(int)row.get("attempts")>=3?"failed":"working";
            }
            db.update("UPDATE import_rows SET state=?,short_url=? WHERE job=? AND position=? AND attempts=?",
                    state,result,row.get("job"),row.get("position"),row.get("attempts"));
        }
    }
}

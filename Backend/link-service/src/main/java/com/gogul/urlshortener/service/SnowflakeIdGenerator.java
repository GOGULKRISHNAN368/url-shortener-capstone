package com.gogul.urlshortener.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SnowflakeIdGenerator {
    private static final long EPOCH = 1704067200000L;
    private final JdbcTemplate db;
    private final int worker;

    public SnowflakeIdGenerator(JdbcTemplate db,@Value("${SNOWFLAKE_WORKER_ID:1}") int worker) {
        if (worker < 0 || worker > 31) throw new IllegalArgumentException("Worker outside 5-bit range");
        this.worker=worker;
        this.db=db;
    }

    public long nextId() {
        // Persist time and sequence together. Even overlapping deployments sharing a worker
        // serialize on its row. A rolled-back creation has no visible ID to reserve.
        long tick=db.queryForObject("""
            INSERT INTO snowflake_workers(worker_id,last_tick) VALUES(?,?)
            ON CONFLICT(worker_id) DO UPDATE
            SET last_tick=greatest(excluded.last_tick,snowflake_workers.last_tick+1)
            RETURNING last_tick
            """, Long.class,worker,(System.currentTimeMillis()-EPOCH)<<12);
        return ((tick >>> 12)<<17) | ((long)worker<<12) | (tick & 4095L);
    }
}

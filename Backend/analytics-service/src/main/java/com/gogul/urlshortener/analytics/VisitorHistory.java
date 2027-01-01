package com.gogul.urlshortener.analytics;

import java.util.*;
import java.time.Instant;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class VisitorHistory {
    // Both keys share one Redis Cluster slot. Never return another link's identity.
    private static final DefaultRedisScript<String> UPDATE = new DefaultRedisScript<>("""
        local z,h=KEYS[1],KEYS[2]
        local t,span,late,cap=tonumber(ARGV[1]),tonumber(ARGV[2]),tonumber(ARGV[3]),tonumber(ARGV[4])
        local cutoff=t-span-late
        local newest=redis.call('ZREVRANGE',z,0,0,'WITHSCORES')
        if newest[2] and tonumber(newest[2])-t>late then return 'late' end
        local function prune(ids)
          for _,id in ipairs(ids) do
            redis.call('ZREM',z,id)
            redis.call('HDEL',h,id)
          end
        end
        prune(redis.call('ZRANGEBYSCORE',z,'-inf','('..cutoff))
        if redis.call('ZADD',z,'NX',t,ARGV[5])==1 then redis.call('HSET',h,ARGV[5],ARGV[6]) end
        prune(redis.call('ZRANGE',z,0,-cap-1))
        local ttl=math.ceil((span+late)/1000)+5
        redis.call('EXPIRE',z,ttl)
        redis.call('EXPIRE',h,ttl)
        local rows=redis.call('ZRANGEBYSCORE',z,t-span,t,'WITHSCORES')
        local seen,same,count,times,ids={},0,0,{},{}
        for i=1,#rows,2 do
          ids[#ids+1]=rows[i]
          times[#times+1]=rows[i+1]
        end
        if #ids==0 then return '0,0,' end
        for _,link in ipairs(redis.call('HMGET',h,unpack(ids))) do
          if link and not seen[link] then seen[link]=true count=count+1 end
          if link==ARGV[6] then same=same+1 end
        end
        return same..','..count..','..table.concat(times,',')
        """, String.class);

    record Snapshot(int same, int distinct, long[] times) {
        static final Snapshot EMPTY = new Snapshot(0,0,new long[0]);
        long recent(long now, int seconds) {
            return Arrays.stream(times).filter(t -> t >= now-seconds*1000L).count();
        }
    }
    private final StringRedisTemplate redis;
    private final BotPolicy policy;
    private final AnalyticsMetrics metrics;
    private volatile long retryAfter;

    public VisitorHistory(StringRedisTemplate redis, BotPolicy policy, AnalyticsMetrics metrics) {
        this.redis=redis;
        this.policy=policy;
        this.metrics=metrics;
    }

    Snapshot observe(ClickEvent event) {
        long t=event.eventTimestamp().toInstant().toEpochMilli();
        long age=Instant.now().toEpochMilli()-t;
        long late=policy.latenessSeconds()*1000L;
        if (age>late || age < -2000) return late();
        if (event.visitorHash()==null || !event.visitorHash().matches("[a-fA-F0-9]{64}")
                || System.currentTimeMillis()<retryAfter) return Snapshot.EMPTY;
        String key="shortly:bot:{"+event.visitorHash()+"}:";
        try {
            String row=redis.execute(UPDATE,List.of(key+"events",key+"links"),Long.toString(t),
                Long.toString(policy.windowSeconds()*1000L),Long.toString(late),Integer.toString(policy.capacity()),
                event.eventId().toString(),Long.toString(event.linkId()));
            if ("late".equals(row)) return late();
            String[] parts=row.split(",");
            long[] times=Arrays.stream(parts).skip(2).mapToLong(Long::parseLong).toArray();
            return new Snapshot(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),times);
        } catch (RuntimeException failure) {
            retryAfter=System.currentTimeMillis()+5000;
            metrics.behaviorFailure();
            return Snapshot.EMPTY;
        }
    }
    private Snapshot late() {
        metrics.registry.counter("shortly.bot.late").increment();
        return Snapshot.EMPTY;
    }
}

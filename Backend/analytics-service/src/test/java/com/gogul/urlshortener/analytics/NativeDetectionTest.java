package com.gogul.urlshortener.analytics;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NativeDetectionTest {
    private final AnalyticsMetrics metrics=new AnalyticsMetrics(new SimpleMeterRegistry());
    private final BotPolicy policy=BotClassificationServiceTest.defaults();
    private final String visitor=UUID.randomUUID().toString().replace("-","").repeat(2);
    private final BotClassificationService service=new BotClassificationService(null,policy,metrics);
    private final DeviceInfo device=new DeviceInfo("Desktop","Unknown","","Unknown","",false,null);
    private static final String BROWSER="Mozilla/5.0 (Windows NT 10.0) Chrome/134.0";
    private static final Map<String,String> NAV=Map.of("accept","text/html","accept-language","en",
        "sec-fetch-mode","navigate","sec-fetch-dest","document");

    ClickEvent event(String ua,Map<String,String> headers,long time) {
        return new ClickEvent(UUID.randomUUID(),1,1,"demo",Instant.ofEpochMilli(time).atOffset(ZoneOffset.UTC),
            "GET",ua,null,headers,visitor,null,null,null,null);
    }

    BotClassificationService.Context context(String ua,Map<String,String> h,long... times) {
        return new BotClassificationService.Context(event(ua,h,times.length==0?0:times[times.length-1]),
            device,new VisitorHistory.Snapshot(times.length,1,times));
    }

    @Test void simulatedEvaluation() {
        var bots=new ArrayList<BotClassificationService.Context>();
        for (String ua:List.of("Googlebot/2.1","bingbot/2","facebookexternalhit/1","Twitterbot/1",
            "Slackbot","Discordbot","TelegramBot","python-requests/2","curl/8","HeadlessChrome/120","UptimeRobot"))
            bots.add(context(ua,Map.of()));
        bots.add(context(BROWSER,NAV));
        bots.add(context(BROWSER,Map.of("accept","*/*","sec-fetch-mode","navigate","sec-fetch-dest","document")));
        bots.add(context(BROWSER,NAV,0,500,1000,1500,2000,2500,3000,3500,4000,4500,5000,5500));
        bots.add(context(null,Map.of()));
        var humans=List.of(context(BROWSER,NAV),context(BROWSER,NAV,0,7000,22000,60000,64000),
            context("Mozilla/5.0 Mobile Safari",NAV),context(BROWSER,Map.of()),context(null,Map.of()),
            context(BROWSER,NAV,0,100,101,402,960,1001,1200,2000,4900,5000,5050,7000));
        for(int n:List.of(1,2,5)) {
            long tp=bots.stream().filter(c->service.score(c,n).trafficType().equals("BOT")).count();
            long fn=bots.stream().filter(c->service.score(c,n).trafficType().equals("LIKELY_HUMAN")).count();
            long tn=humans.stream().filter(c->service.score(c,n).trafficType().equals("LIKELY_HUMAN")).count();
            long fp=humans.stream().filter(c->service.score(c,n).trafficType().equals("BOT")).count();
            System.out.printf("EVAL detectors=%d tp=%d fn=%d tn=%d fp=%d unknown=%d%n",n,tp,fn,tn,fp,21-tp-fn-tn-fp);
        }
        assertThat(service.score(bots.get(13),5).trafficType()).isEqualTo("BOT");
        assertThat(service.score(humans.get(5),5).trafficType()).isEqualTo("UNKNOWN");
        assertThat(service.score(humans.get(1),5).trafficType()).isEqualTo("LIKELY_HUMAN");
        assertThat(service.score(bots.get(12),5).trafficType()).isEqualTo("UNKNOWN");
    }

    @Test void outage() {
        var redis=mock(StringRedisTemplate.class);
        when(redis.execute(any(org.springframework.data.redis.core.script.RedisScript.class),anyList(),any(Object[].class)))
            .thenThrow(new IllegalStateException());
        var engine=new BotClassificationService(new VisitorHistory(redis,policy,metrics),policy,metrics);
        assertThat(engine.classify(event(null,null,System.currentTimeMillis()),device).trafficType()).isEqualTo("UNKNOWN");
        assertThat(engine.classify(event("curl/8",null,System.currentTimeMillis()),device).trafficType()).isEqualTo("BOT");
    }

    @Test @EnabledIfEnvironmentVariable(named="SHORTLY_BOT_FIXTURE",matches="yes")
    void realRedis() {
        var factory=new LettuceConnectionFactory("127.0.0.1",16389);
        factory.afterPropertiesSet();
        try {
            var redis=new StringRedisTemplate(factory);
            var history=new VisitorHistory(redis,policy,metrics);
            long t=System.currentTimeMillis()-8000;
            ClickEvent e=event(BROWSER,NAV,t);
            assertThat(history.observe(e).times()).containsExactly(t);
            history.observe(event(BROWSER,NAV,t+6000));
            assertThat(history.observe(event(BROWSER,NAV,t+2000)).times()).containsExactly(t,t+2000);
            assertThat(history.observe(e).times()).containsExactly(t);
            assertThat(history.observe(event(BROWSER,NAV,t-90000)).times()).isEmpty();
            var restarted=new VisitorHistory(redis,policy,metrics);
            assertThat(restarted.observe(event(BROWSER,NAV,t+7000)).same()).isEqualTo(4);
            java.util.stream.IntStream.range(0,270).parallel().forEach(i->history.observe(event(BROWSER,NAV,t+7100+i)));
            assertThat(history.observe(event(BROWSER,NAV,t+7600)).times()).hasSize(policy.capacity());
            var engine=new BotClassificationService(restarted,policy,metrics);
            for(int i=0;i<100;i++) engine.classify(event(BROWSER,NAV,System.currentTimeMillis()),device);
            var latency=metrics.registry.get("shortly.bot.classification").timer();
            System.out.printf("FIXTURE count=%d meanMs=%.3f maxMs=%.3f%n",latency.count(),
                latency.mean(java.util.concurrent.TimeUnit.MILLISECONDS),
                latency.max(java.util.concurrent.TimeUnit.MILLISECONDS));
            assertThat(latency.count()).isEqualTo(100);
        } finally { factory.destroy(); }
    }
}

package com.gogul.urlshortener.analytics;

import java.util.*;
import org.springframework.stereotype.Service;
import io.micrometer.core.instrument.Timer;

@Service
public class BotClassificationService {
    record Context(ClickEvent event, DeviceInfo device, VisitorHistory.Snapshot history) {}
    record Signal(int points, String reason, String category, boolean human) {
        static final Signal NONE = new Signal(0,"",null,false);
        static Signal risk(int points,String reason) { return new Signal(points,reason,null,false); }
    }
    interface Detector { Signal detect(Context context); }

    private final VisitorHistory history;
    private final BotPolicy policy;
    private final AnalyticsMetrics metrics;
    private final List<Detector> detectors;

    public BotClassificationService(VisitorHistory history, BotPolicy policy, AnalyticsMetrics metrics) {
        this.history=history;
        this.policy=policy;
        this.metrics=metrics;
        detectors=List.of(this::signature,this::headers,this::frequency,this::periodicity,this::behaviour);
    }

    public AnalyticsClassification classify(ClickEvent event, DeviceInfo device) {
        Timer.Sample timer=Timer.start();
        try {
            return score(new Context(event,device,history.observe(event)),detectors.size());
        } finally {
            timer.stop(metrics.registry.timer("shortly.bot.classification"));
        }
    }

    AnalyticsClassification score(Context context,int detectorCount) {
        List<String> reasons=new ArrayList<>();
        String category=null;
        int points=0, families=0;
        boolean human=false, failed=false;
        for (Detector detector : detectors.subList(0,detectorCount)) {
            try {
                Signal signal=detector.detect(context);
                if (signal.category()!=null) category=signal.category();
                human |= signal.human();
                if (signal.points()>0) {
                    points+=signal.points();
                    families++;
                }
                if (!signal.reason().isEmpty()) reasons.add(signal.reason()+" (+"+signal.points()+")");
            } catch (RuntimeException unavailable) {
                metrics.registry.counter("shortly.bot.detector.failures").increment();
                failed=true;
            }
        }
        // A declared signature can stand alone. Behavioural evidence needs independent support.
        boolean bot=points>=policy.threshold() && (category!=null || families>=2);
        String type=bot ? "BOT" : human && !failed && points==0 && category==null ? "LIKELY_HUMAN" : "UNKNOWN";
        if (bot && category==null) category="Behavioural automation";
        return new AnalyticsClassification(type,Math.min(100,points),category,
            reasons.isEmpty()?"insufficient evidence":String.join("; ",reasons),policy.version());
    }

    Signal signature(Context c) {
        String ua=lower(c.event.userAgent());
        String category;
        if (ua.matches(".*(googlebot|bingbot|duckduckbot|baiduspider|yandexbot).*")) category="Search crawler";
        else if (ua.matches(".*(facebookexternalhit|twitterbot|linkedinbot|pinterestbot).*")) category="Social preview";
        else if (ua.matches(".*(slackbot|discordbot|telegrambot|whatsapp).*")) category="Messaging preview";
        else if (ua.matches(".*(uptimerobot|pingdom|statuscake|prometheus/).*")) category="Monitoring";
        else if (ua.matches(".*(headlesschrome|phantomjs|playwright).*")) category="Headless browser";
        else if (ua.matches(".*(curl/|wget/|python-requests|python-httpx|go-http-client|libwww-perl|aiohttp|k6/).*")) category="HTTP client";
        else if (c.device.robot() || ua.matches(".*(crawler|spider|bot/).*")) category="Other crawler";
        else return Signal.NONE;
        return new Signal(policy.signature(),"Declared "+category,category,false);
    }

    Signal headers(Context c) {
        var h=c.event.navigationHeaders();
        String ua=lower(c.event.userAgent());
        if (h==null || !ua.startsWith("mozilla/") || !"GET".equalsIgnoreCase(c.event.requestMethod())) return Signal.NONE;
        String accept=lower(h.get("accept")), mode=lower(h.get("sec-fetch-mode")), dest=lower(h.get("sec-fetch-dest"));
        String platform=lower(h.get("sec-ch-ua-platform"));
        boolean navigation="navigate".equals(mode) && "document".equals(dest);
        boolean conflict=(platform.contains("windows") && ua.contains("android"))
            || (platform.contains("android") && ua.contains("windows nt"))
            || ("?1".equals(h.get("sec-ch-ua-mobile")) && ua.contains("windows nt"))
            || (ua.contains("firefox/") && lower(h.get("sec-ch-ua")).contains("chromium"))
            || ("document".equals(dest) && !mode.isEmpty() && !"navigate".equals(mode))
            || (navigation && !accept.isEmpty() && !accept.contains("text/html"));
        if (conflict) return Signal.risk(policy.headers(),"Conflicting browser headers");
        if (navigation && accept.contains("text/html") && !lower(h.get("accept-language")).isBlank()
                && !h.containsKey("purpose") && !h.containsKey("sec-purpose"))
            return new Signal(0,"Consistent browser navigation",null,true);
        return Signal.NONE;
    }

    private static String lower(String s) { return s==null?"":s.toLowerCase(Locale.ROOT); }

    Signal frequency(Context c) {
        long t=c.event.eventTimestamp().toInstant().toEpochMilli();
        var h=c.history;
        if (h.recent(t,policy.burstSeconds())>=policy.burst() || h.recent(t,policy.rateSeconds())>=policy.rate()
                || h.times().length>=policy.sustained()) return Signal.risk(policy.frequency(),"High event rate");
        return Signal.NONE;
    }

    Signal periodicity(Context c) {
        long[] times=c.history.times();
        int n=times.length-1;
        if (n<policy.intervals()) return Signal.NONE;
        double mean=(times[n]-times[0])/(double)n;
        if (mean<=0) return Signal.NONE;
        double squares=0;
        for (int i=1;i<=n;i++) squares+=Math.pow(times[i]-times[i-1]-mean,2);
        return Math.sqrt(squares/n)/mean<=policy.maxCv()
            ? Signal.risk(policy.periodic(),"Regular intervals") : Signal.NONE;
    }

    Signal behaviour(Context c) {
        if (c.history.distinct()>=policy.distinct()) return Signal.risk(policy.behaviour(),"Many distinct links");
        if (c.history.same()>=policy.repeats() && c.history.same()>=0.8*c.history.times().length)
            return Signal.risk(policy.behaviour(),"Repeated single link");
        return Signal.NONE;
    }
}

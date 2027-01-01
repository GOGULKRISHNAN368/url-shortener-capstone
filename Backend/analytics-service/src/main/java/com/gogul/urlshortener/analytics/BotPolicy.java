package com.gogul.urlshortener.analytics;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(BotPolicy.class)
class BotConfiguration {}

@ConfigurationProperties("app.analytics.bot")
public record BotPolicy(
    @DefaultValue("native-1") String version,
    @DefaultValue("80") int signature, @DefaultValue("20") int headers,
    @DefaultValue("25") int frequency, @DefaultValue("30") int periodic,
    @DefaultValue("15") int behaviour, @DefaultValue("65") int threshold,
    @DefaultValue("10") int burstSeconds, @DefaultValue("60") int rateSeconds,
    @DefaultValue("300") int windowSeconds, @DefaultValue("60") int latenessSeconds,
    @DefaultValue("12") int burst, @DefaultValue("35") int rate,
    @DefaultValue("100") int sustained, @DefaultValue("12") int repeats,
    @DefaultValue("20") int distinct, @DefaultValue("8") int intervals,
    @DefaultValue("0.08") double maxCv, @DefaultValue("256") int capacity) {
    public BotPolicy {
        if (!version.matches("[a-zA-Z0-9._-]{1,32}") || threshold < 1 || threshold > 100
            || java.util.stream.IntStream.of(signature,headers,frequency,periodic,behaviour).anyMatch(x -> x<0 || x>100)
            || burstSeconds<1 || burstSeconds>=rateSeconds || rateSeconds>=windowSeconds || windowSeconds>3600
            || latenessSeconds<1 || latenessSeconds>3600 || capacity<10 || capacity>1024
            || intervals<4 || intervals>=capacity || !(maxCv>0 && maxCv<1)
            || java.util.stream.IntStream.of(burst,rate,sustained,repeats,distinct).anyMatch(x -> x<2 || x>capacity))
            throw new IllegalArgumentException("Invalid bot detection policy");
    }
}

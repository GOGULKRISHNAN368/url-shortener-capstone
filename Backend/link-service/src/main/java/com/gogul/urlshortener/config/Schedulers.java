package com.gogul.urlshortener.config;

import org.springframework.context.annotation.*;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
public class Schedulers {
    @Bean ThreadPoolTaskScheduler healthScheduler() { return new ThreadPoolTaskScheduler(); }
    @Bean ThreadPoolTaskScheduler importScheduler() { return new ThreadPoolTaskScheduler(); }
    @Bean ThreadPoolTaskScheduler taskScheduler() { return new ThreadPoolTaskScheduler(); }
}

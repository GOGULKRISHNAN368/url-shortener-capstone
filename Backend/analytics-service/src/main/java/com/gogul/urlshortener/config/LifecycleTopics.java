package com.gogul.urlshortener.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.*;

@Configuration
class LifecycleTopics {
    @org.springframework.beans.factory.annotation.Value("${app.analytics.topic-replication-factor:1}")
    private short replication;

    @Bean NewTopic links() { return new NewTopic("shortly-link-events",3,replication); }
    @Bean NewTopic failedLinks() { return new NewTopic("shortly-link-events-dlt",3,replication); }
}

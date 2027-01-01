package com.gogul.urlshortener.config;

import io.lettuce.core.ClientOptions;
import org.springframework.boot.autoconfigure.data.redis.LettuceClientConfigurationBuilderCustomizer;
import org.springframework.context.annotation.*;

@Configuration
class RedisFallback {
    @Bean
    LettuceClientConfigurationBuilderCustomizer rejectDisconnectedCommands() {
        return builder -> builder.clientOptions(ClientOptions.builder()
                .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .autoReconnect(true).build());
    }
}

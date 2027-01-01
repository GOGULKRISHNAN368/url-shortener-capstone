package com.gogul.urlshortener.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class SafeBrowsingConfig {

    @Bean
    public RestClient safeBrowsingRestClient(
            @Value("${app.safe-browsing.base-url:https://safebrowsing.googleapis.com/v5}") String baseUrl,
            @Value("${app.safe-browsing.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${app.safe-browsing.read-timeout-ms:4000}") int readTimeoutMs) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}

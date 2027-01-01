package com.gogul.urlshortener.config;

import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class CorsConfig implements WebMvcConfigurer {

    private final String[] frontendOrigins;

    public CorsConfig(
            @Value("${app.frontend-origins:http://localhost:5173,http://127.0.0.1:5173}") String frontendOrigins) {
        this.frontendOrigins = Arrays.stream(frontendOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isBlank())
                .toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // Match the assignment route before the general API policy.
        registry.addMapping("/api/campaigns/*/links/*")
                .allowedOrigins(frontendOrigins)
                .allowedMethods("PUT", "OPTIONS")
                .allowedHeaders("Content-Type", "X-XSRF-TOKEN", "Authorization")
                .allowCredentials(true)
                .maxAge(3600);
        registry.addMapping("/api/**")
                .allowedOrigins(frontendOrigins)
                .allowedMethods("GET", "POST", "OPTIONS")
                .allowedHeaders("Content-Type", "X-XSRF-TOKEN", "Authorization")
                .allowCredentials(true)
                .maxAge(3600);
    }
}

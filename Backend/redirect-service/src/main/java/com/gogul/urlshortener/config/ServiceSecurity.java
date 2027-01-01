package com.gogul.urlshortener.config;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class ServiceSecurity {
    @Bean
    SecurityFilterChain chain(HttpSecurity http, @org.springframework.beans.factory.annotation.Value("${app.auth.cookie-name}") String name) throws Exception {
        http.sessionManagement(s -> s.sessionCreationPolicy(org.springframework.security.config.http.SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health/**").permitAll()
                .requestMatchers("/r/*","/*","/api/preview/*").permitAll().anyRequest().denyAll());
        
        return http.build();
    }
}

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
                .requestMatchers("/api/analytics/**").authenticated().anyRequest().denyAll());
        http.oauth2ResourceServer(o -> o.jwt(org.springframework.security.config.Customizer.withDefaults())
            .bearerTokenResolver(r -> {
                if (r.getCookies() != null) for (var c : r.getCookies()) if (name.equals(c.getName())) return c.getValue();
                return null;
            }));
        return http.build();
    }
}

package com.gogul.urlshortener.analytics;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ClientIpResolver {
    private final Set<String> trustedProxyAddresses;

    public ClientIpResolver(@Value("${app.analytics.trusted-proxy-addresses:127.0.0.1,::1}") String trustedProxies) {
        trustedProxyAddresses = Arrays.stream(trustedProxies.split(","))
                .map(String::trim).filter(value -> !value.isBlank()).collect(Collectors.toUnmodifiableSet());
    }

    public String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (!trustedProxyAddresses.contains(remote)) return remote;
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded == null || forwarded.isBlank()) return remote;
        return forwarded.split(",")[0].trim();
    }
}

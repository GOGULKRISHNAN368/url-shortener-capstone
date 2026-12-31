package com.gogul.urlshortener.service;

import java.time.Duration;
import java.time.Instant;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

@Service
public class AuthCookieService {

    private final String accessCookieName;
    private final String refreshCookieName;
    private final boolean secure;
    private final String sameSite;
    private final String domain;
    private final Duration accessLifetime;

    public AuthCookieService(
            @Value("${app.auth.cookie-name:shortly_access_token}") String accessCookieName,
            @Value("${app.auth.refresh-cookie-name:shortly_refresh_token}") String refreshCookieName,
            @Value("${app.auth.cookie-secure:false}") boolean secure,
            @Value("${app.auth.cookie-same-site:Lax}") String sameSite,
            @Value("${app.auth.cookie-domain:}") String domain,
            @Value("${app.jwt.access-token-minutes:15}") long accessTokenMinutes) {
        this.accessCookieName = accessCookieName;
        this.refreshCookieName = refreshCookieName;
        this.secure = secure;
        this.sameSite = sameSite;
        this.domain = domain == null ? "" : domain.trim();
        this.accessLifetime = Duration.ofMinutes(Math.max(1, accessTokenMinutes));
    }

    public void writeAuthenticationCookies(
            HttpServletResponse response,
            String accessToken,
            String refreshToken,
            Instant refreshExpiresAt) {
        add(response, accessCookieName, accessToken, accessLifetime);
        Duration refreshLifetime = Duration.between(Instant.now(), refreshExpiresAt);
        add(response, refreshCookieName, refreshToken, refreshLifetime.isNegative() ? Duration.ZERO : refreshLifetime);
    }

    public void clearAuthenticationCookies(HttpServletResponse response) {
        add(response, accessCookieName, "", Duration.ZERO);
        add(response, refreshCookieName, "", Duration.ZERO);
    }

    public String refreshToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (refreshCookieName.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void add(HttpServletResponse response, String name, String value, Duration maxAge) {
        ResponseCookie.ResponseCookieBuilder builder = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/")
                .maxAge(maxAge);
        if (!domain.isBlank()) builder.domain(domain);
        response.addHeader(HttpHeaders.SET_COOKIE, builder.build().toString());
    }
}

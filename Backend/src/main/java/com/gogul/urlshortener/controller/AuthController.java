package com.gogul.urlshortener.controller;

import java.util.Map;

import com.gogul.urlshortener.dto.AuthenticatedUserResponse;
import com.gogul.urlshortener.service.UserService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserService userService;
    private final String cookieName;
    private final boolean secureCookie;
    private final String sameSite;

    public AuthController(
            UserService userService,
            @Value("${app.auth.cookie-name:shortly_access_token}") String cookieName,
            @Value("${app.auth.cookie-secure:false}") boolean secureCookie,
            @Value("${app.auth.cookie-same-site:Lax}") String sameSite) {
        this.userService = userService;
        this.cookieName = cookieName;
        this.secureCookie = secureCookie;
        this.sameSite = sameSite;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of("token", csrfToken.getToken());
    }

    @GetMapping("/me")
    public AuthenticatedUserResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        return userService.toResponse(userService.requireUser(Long.parseLong(jwt.getSubject())));
    }

    @PostMapping("/logout")
    public void logout(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite(sameSite)
                .path("/")
                .maxAge(0)
                .build()
                .toString());
    }
}

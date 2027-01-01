package com.gogul.urlshortener.controller;

import java.util.Map;

import com.gogul.urlshortener.dto.AuthenticatedUserResponse;
import com.gogul.urlshortener.model.UserRecord;
import com.gogul.urlshortener.service.AuthCookieService;
import com.gogul.urlshortener.service.JwtTokenService;
import com.gogul.urlshortener.service.RedisRefreshSessionService;
import com.gogul.urlshortener.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    private final JwtTokenService jwtTokenService;
    private final RedisRefreshSessionService refreshSessionService;
    private final AuthCookieService authCookieService;

    public AuthController(
            UserService userService,
            JwtTokenService jwtTokenService,
            RedisRefreshSessionService refreshSessionService,
            AuthCookieService authCookieService) {
        this.userService = userService;
        this.jwtTokenService = jwtTokenService;
        this.refreshSessionService = refreshSessionService;
        this.authCookieService = authCookieService;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of("token", csrfToken.getToken());
    }

    @GetMapping("/me")
    public AuthenticatedUserResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        return userService.toResponse(userService.requireUser(Long.parseLong(jwt.getSubject())));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Map<String, String>> refresh(
            HttpServletRequest request,
            HttpServletResponse response) {
        String rawRefreshToken = authCookieService.refreshToken(request);
        RedisRefreshSessionService.RotationResult rotation = refreshSessionService.rotate(rawRefreshToken);
        if (!rotation.valid()) {
            authCookieService.clearAuthenticationCookies(response);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("message", "Refresh session is invalid or expired"));
        }

        try {
            UserRecord user = userService.requireUser(rotation.userId());
            String accessToken = jwtTokenService.issue(user);
            authCookieService.writeAuthenticationCookies(response, accessToken, rotation.rawToken(), rotation.expiresAt());
            return ResponseEntity.ok(Map.of("status", "refreshed"));
        } catch (RuntimeException exception) {
            refreshSessionService.revokeFamily(rotation.familyId());
            authCookieService.clearAuthenticationCookies(response);
            throw exception;
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request, HttpServletResponse response) {
        String rawRefreshToken = authCookieService.refreshToken(request);
        authCookieService.clearAuthenticationCookies(response);
        refreshSessionService.revoke(rawRefreshToken);
        return ResponseEntity.ok(Map.of("status", "logged_out"));
    }
}

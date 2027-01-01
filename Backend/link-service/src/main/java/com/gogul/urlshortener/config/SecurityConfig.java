package com.gogul.urlshortener.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

import com.gogul.urlshortener.service.JwtTokenService;
import com.gogul.urlshortener.service.AuthCookieService;
import com.gogul.urlshortener.service.RedisRefreshSessionService;
import com.gogul.urlshortener.service.UserService;
import com.gogul.urlshortener.model.UserRecord;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationSuccessHandler authenticationSuccessHandler,
            AuthenticationFailureHandler authenticationFailureHandler,
            @Value("${app.auth.cookie-secure:false}") boolean secureCookies,
            BearerTokenResolver bearerTokenResolver) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(cookie -> {
            cookie.sameSite("Lax");
            if (secureCookies) cookie.secure(true);
        });
        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        http
                .cors(cors -> { })
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .ignoringRequestMatchers("/api/external/links")
                        .ignoringRequestMatchers(request -> request.getRequestURI().startsWith("/oauth2/")))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), apiRequestMatcher()))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/oauth2/**", "/login/**", "/r/**", "/{shortCode}", "/error", "/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers("/api/external/links").permitAll()
                        .requestMatchers("/api/campaigns","/api/campaigns/**").authenticated()
                        .requestMatchers("/api/links", "/api/links/**").authenticated()
                        .requestMatchers("/api/analytics", "/api/analytics/**").authenticated()
                        .anyRequest().denyAll())
                .oauth2Login(oauth -> oauth
                        .successHandler(authenticationSuccessHandler)
                        .failureHandler(authenticationFailureHandler))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(bearerTokenResolver)
                        .jwt(jwt -> { }));
        return http.build();
    }

    @Bean
    public AuthenticationSuccessHandler authenticationSuccessHandler(
            UserService userService,
            JwtTokenService jwtTokenService,
            RedisRefreshSessionService refreshSessionService,
            AuthCookieService authCookieService,
            @Value("${app.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
        return (request, response, authentication) -> {
            if (!(authentication.getPrincipal() instanceof OidcUser oidcUser)) {
                response.sendRedirect(frontendBaseUrl + "/auth?error=google_auth_failed");
                return;
            }
            try {
                UserRecord user = userService.upsertGoogleUser(oidcUser);
                String accessToken = jwtTokenService.issue(user);
                RedisRefreshSessionService.IssuedRefreshSession refreshSession = refreshSessionService.create(user.id());
                authCookieService.writeAuthenticationCookies(response, accessToken, refreshSession.rawToken(), refreshSession.expiresAt());
                response.sendRedirect(frontendBaseUrl + "/dashboard");
            } catch (RuntimeException exception) {
                log.error("Google sign-in completed but Shortly session creation failed", exception);
                response.sendRedirect(frontendBaseUrl + "/auth?error=google_auth_failed");
            }
        };
    }

    @Bean
    public AuthenticationFailureHandler authenticationFailureHandler(
            @Value("${app.frontend-base-url:http://localhost:5173}") String frontendBaseUrl) {
        return (request, response, exception) -> response.sendRedirect(frontendBaseUrl + "/auth?error=google_auth_failed");
    }

    @Bean
    public BearerTokenResolver bearerTokenResolver(
            @Value("${app.auth.cookie-name:shortly_access_token}") String cookieName) {
        DefaultBearerTokenResolver headerResolver = new DefaultBearerTokenResolver();
        return request -> {
            String headerToken = headerResolver.resolve(request);
            if (headerToken != null) return headerToken;
            Cookie[] cookies = request.getCookies();
            if (cookies == null) return null;
            for (Cookie cookie : cookies) {
                if (cookieName.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
            return null;
        };
    }

    private RequestMatcher apiRequestMatcher() {
        return request -> request.getRequestURI().startsWith("/api/");
    }
}

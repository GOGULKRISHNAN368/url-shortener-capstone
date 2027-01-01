package com.gogul.urlshortener.config;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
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
    static BeanPostProcessor oauthSessionFilterMapping() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                if ("sessionRepositoryFilterRegistration".equals(name)
                        && bean instanceof DelegatingFilterProxyRegistrationBean registration) {
                    // OAuth needs Redis-backed authorization state. JWT APIs must not
                    // load or save that session, even if a browser sends its cookie.
                    registration.setUrlPatterns(java.util.List.of("/oauth2/*", "/login/*"));
                }
                return bean;
            }
        };
    }

    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            @Value("${app.auth.cookie-secure:false}") boolean secureCookies,
            BearerTokenResolver bearerTokenResolver,
            JwtDecoder jwtDecoder) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookieCustomizer(cookie -> {
            cookie.sameSite("Lax");
            if (secureCookies) cookie.secure(true);
        });
        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);
        // The resource-server DSL exempts every token its resolver recognizes from CSRF.
        // Our resolver also reads an ambient cookie, which must remain CSRF-protected.
        JwtAuthenticationProvider provider = new JwtAuthenticationProvider(jwtDecoder);
        AuthenticationManager jwtAuthentication = provider::authenticate;
        BearerTokenAuthenticationFilter jwtFilter = new BearerTokenAuthenticationFilter(jwtAuthentication);
        jwtFilter.setBearerTokenResolver(bearerTokenResolver);
        jwtFilter.setAuthenticationEntryPoint(new BearerTokenAuthenticationEntryPoint());

        http
                .securityMatcher("/api", "/api/**")
                .cors(cors -> { })
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .ignoringRequestMatchers("/api/external/links")
                        .ignoringRequestMatchers(request -> {
                            String header = request.getHeader("Authorization");
                            return header != null && header.matches("(?i)Bearer [a-z0-9._~+/=-]+");
                        }))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/api/auth/csrf").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers("/api/external/links").permitAll()
                        .requestMatchers("/api/campaigns","/api/campaigns/**").authenticated()
                        .requestMatchers("/api/links", "/api/links/**").authenticated()
                        .requestMatchers("/api/analytics", "/api/analytics/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterAt(jwtFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain oauthSecurityFilterChain(
            HttpSecurity http,
            AuthenticationSuccessHandler authenticationSuccessHandler,
            AuthenticationFailureHandler authenticationFailureHandler) throws Exception {
        http.cors(cors -> { })
                .csrf(csrf -> csrf.ignoringRequestMatchers("/oauth2/**"))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/oauth2/**", "/login/**", "/r/**", "/{shortCode}", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .anyRequest().denyAll())
                .oauth2Login(oauth -> oauth
                        .successHandler(authenticationSuccessHandler)
                        .failureHandler(authenticationFailureHandler));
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

}

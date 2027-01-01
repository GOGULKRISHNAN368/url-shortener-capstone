package com.gogul.urlshortener.config;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.gogul.urlshortener.service.JwtTokenService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;

import java.util.List;

@Configuration
public class JwtConfig {

    @Bean
    public SecretKey shortlyJwtSecret(@Value("${app.jwt.secret-base64}") String secretBase64) {
        return new SecretKeySpec(JwtTokenService.decodeSecret(secretBase64), "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(SecretKey shortlyJwtSecret) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(shortlyJwtSecret));
    }

    @Bean
    public JwtDecoder jwtDecoder(
            SecretKey shortlyJwtSecret,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.audience}") String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(shortlyJwtSecret)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuer);
        OAuth2TokenValidator<Jwt> audienceValidator = new JwtClaimValidator<List<String>>("aud", values -> values != null && values.contains(audience));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(issuerValidator, audienceValidator));
        return decoder;
    }
}

package com.gogul.urlshortener.config;

import java.security.*;
import java.security.interfaces.*;
import java.security.spec.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;

@Configuration
public class JwtConfig {
    @Bean
    RSAPublicKey verificationKey(@Value("${JWT_PUBLIC_KEY}") String encoded) throws GeneralSecurityException {
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(encoded)));
    }

    @Bean
    JwtEncoder encoder(RSAPublicKey pub, @Value("${JWT_PRIVATE_KEY}") String encoded) throws GeneralSecurityException {
        var key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded)));
        var jwk = new com.nimbusds.jose.jwk.RSAKey.Builder(pub).privateKey(key).build();
        return new NimbusJwtEncoder(new com.nimbusds.jose.jwk.source.ImmutableJWKSet<>(new com.nimbusds.jose.jwk.JWKSet(jwk)));
    }
    @Bean
    JwtDecoder decoder(RSAPublicKey pub, @Value("${app.jwt.issuer}") String issuer,
                       @Value("${app.jwt.audience}") String audience) {
        var decoder = NimbusJwtDecoder.withPublicKey(pub).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),
                new JwtClaimValidator<List<String>>("aud", a -> a != null && a.contains(audience)),
                new JwtClaimValidator<java.time.Instant>("exp", Objects::nonNull)));
        return decoder;
    }
}

package com.gogul.urlshortener.config;

import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.*;
import static org.assertj.core.api.Assertions.*;

class JwtConfigTest {
    private final Instant now=Instant.now();
    private String fixture(KeyPair pair,String issuer,String audience,Instant expiry) {
        var key=new com.nimbusds.jose.jwk.RSAKey.Builder((RSAPublicKey)pair.getPublic()).privateKey(pair.getPrivate()).build();
        var encoder=new NimbusJwtEncoder(new com.nimbusds.jose.jwk.source.ImmutableJWKSet<>(new com.nimbusds.jose.jwk.JWKSet(key)));
        var claims=JwtClaimsSet.builder().issuer(issuer).audience(List.of(audience)).subject("1").issuedAt(now.minusSeconds(600));
        if (expiry!=null) claims.expiresAt(expiry);
        return encoder.encode(JwtEncoderParameters.from(claims.build())).getTokenValue();
    }

    @Test void publicKeyIsSufficientAndClaimsAreMandatory() throws Exception {
        var generator=KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair=generator.generateKeyPair();
        var config=new JwtConfig();
        var key=config.verificationKey(Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        var decoder=config.decoder(key,"issuer","web");
        Instant valid=now.plusSeconds(300);
        assertThat(decoder.decode(fixture(pair,"issuer","web",valid)).getSubject()).isEqualTo("1");
        for(String token:List.of(fixture(pair,"issuer","other",valid),fixture(pair,"other","web",valid),
                fixture(pair,"issuer","web",null),fixture(pair,"issuer","web",now.minusSeconds(180)),
                fixture(generator.generateKeyPair(),"issuer","web",valid))) {
            assertThatThrownBy(()->decoder.decode(token)).isInstanceOf(JwtException.class);
        }
    }
}

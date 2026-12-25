package com.espacio.backend.identity.infrastructure.adapter.out;

import com.espacio.backend.identity.application.port.out.LocalTokenIssuerPort;
import com.espacio.backend.identity.domain.UserAccount;
import com.espacio.backend.shared.security.BackendSecurityProperties;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class HmacJwtTokenIssuerAdapter implements LocalTokenIssuerPort {

    public static final String DEFAULT_LOCAL_SECRET = "espacio-local-dev-only-jwt-secret-change-in-cloud-32bytes!";
    private static final long TOKEN_TTL_SECONDS = 8 * 60 * 60; // 8 hours

    private final BackendSecurityProperties securityProperties;

    public HmacJwtTokenIssuerAdapter(BackendSecurityProperties securityProperties) {
        this.securityProperties = securityProperties;
    }

    @Override
    public IssuedToken issueToken(UserAccount account) {
        String secret = resolveSigningSecret(securityProperties);
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(TOKEN_TTL_SECONDS);

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("espacio-local-auth")
                .subject(account.userId().toString())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(expiresAt))
                .claim("preferred_username", account.username())
                .claim("name", account.username())
                .claim("roles", List.of(account.role().name()))
                .claim("realm_access", Map.of("roles", List.of(account.role().name().toLowerCase(Locale.ROOT))))
                .build();

        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return new IssuedToken(jwt.serialize(), expiresAt);
        } catch (JOSEException ex) {
            throw new IllegalStateException("Failed to sign local JWT token", ex);
        }
    }

    public static String resolveSigningSecret(BackendSecurityProperties securityProperties) {
        if (securityProperties != null
                && securityProperties.localJwt() != null
                && securityProperties.localJwt().secret() != null
                && securityProperties.localJwt().secret().length() >= 32) {
            return securityProperties.localJwt().secret();
        }
        return DEFAULT_LOCAL_SECRET;
    }
}

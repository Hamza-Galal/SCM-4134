package com.scm4134.enrolment;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

final class JwtTestSupport {

    static final String SECRET = UUID.randomUUID() + UUID.randomUUID().toString();
    static final String ISSUER = "https://auth.scm-4134.example.com";
    static final String AUDIENCE = "scm-4134-api";

    private JwtTestSupport() {
    }

    static String userToken() {
        return token("USER", Duration.ofMinutes(10), ISSUER, AUDIENCE, SECRET);
    }

    static String adminToken() {
        return token("ADMIN", Duration.ofMinutes(10), ISSUER, AUDIENCE, SECRET);
    }

    static String token(String role, Duration validFor, String issuer, String audience, String secret) {
        try {
            Instant now = Instant.now();
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .audience(audience)
                    .subject("test-" + role.toLowerCase())
                    .claim("roles", List.of(role))
                    .issueTime(Date.from(now))
                    .expirationTime(Date.from(now.plus(validFor)))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
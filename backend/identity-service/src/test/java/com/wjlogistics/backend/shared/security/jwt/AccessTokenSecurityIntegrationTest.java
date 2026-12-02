package com.wjlogistics.backend.shared.security.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AccessTokenSecurityIntegrationTest {

    private static RsaKeyProvider keyProvider;

    private static JwtDecoder decoder;

    @BeforeAll
    static void setUp() {

        keyProvider = new RsaKeyProvider(
                RsaTestKeySupport.keyPair()
        );

        JwtProperties properties = new JwtProperties(
                "wjlogistics",
                "wjlogistics-api",
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                Duration.ofSeconds(30)
        );

        decoder = new JwtDecoderConfiguration()
                .jwtDecoder(keyProvider, properties);
    }

    private JWTClaimsSet.Builder validClaims() {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        return new JWTClaimsSet.Builder()
                .issuer("wjlogistics")
                .audience("wjlogistics-api")
                .subject(UUID.randomUUID().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(
                        Date.from(now.plusSeconds(900))
                )
                .claim("role", "ADMIN")
                .claim("token_use", "access");
    }

    private String sign(
            JWTClaimsSet claims,
            String keyId
    ) throws Exception {

        JWSHeader.Builder header =
                new JWSHeader.Builder(
                        JWSAlgorithm.RS256
                );

        if (keyId != null) {
            header.keyID(keyId);
        }

        SignedJWT token = new SignedJWT(
                header.build(),
                claims
        );

        token.sign(
                new RSASSASigner(
                        keyProvider.getPrivateKey()
                )
        );

        String serialized = token.serialize();

        assertTrue(
                SignedJWT.parse(serialized).verify(
                        new RSASSAVerifier(
                                keyProvider.getPublicKey()
                        )
                )
        );

        return serialized;
    }

    private String sign(JWTClaimsSet claims)
            throws Exception {

        return sign(
                claims,
                keyProvider.getKeyId()
        );
    }

    private void assertRejected(
            String token,
            String expectedDescription
    ) {

        JwtValidationException exception =
                assertThrows(
                        JwtValidationException.class,
                        () -> decoder.decode(token)
                );

        assertTrue(
                exception.getErrors()
                        .stream()
                        .anyMatch(error ->
                                "invalid_token".equals(
                                        error.getErrorCode()
                                )
                                && expectedDescription.equals(
                                        error.getDescription()
                                )
                        ),
                () -> exception.getErrors().toString()
        );
    }

    @Test
    void shouldAcceptCorrectlySignedValidToken()
            throws Exception {

        String token = sign(
                validClaims().build()
        );

        assertDoesNotThrow(
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingTokenUse()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .claim("token_use", null)
                        .build()),
                "Invalid token use"
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "refresh",
            "id",
            "ACCESS"
    })
    void shouldRejectIncorrectTokenUse(String value)
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .claim("token_use", value)
                        .build()),
                "Invalid token use"
        );
    }

    @Test
    void shouldRejectMissingSubject()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .subject(null)
                        .build()),
                "Invalid token subject"
        );
    }

    @Test
    void shouldRejectInvalidSubject()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .subject("invalid-user-id")
                        .build()),
                "Invalid token subject"
        );
    }

    @Test
    void shouldRejectMissingTokenIdentifier()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .jwtID(null)
                        .build()),
                "Invalid token identifier"
        );
    }

    @Test
    void shouldRejectInvalidTokenIdentifier()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .jwtID("invalid-token-id")
                        .build()),
                "Invalid token identifier"
        );
    }

    @Test
    void shouldRejectMissingRole()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .claim("role", null)
                        .build()),
                "Invalid token role"
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "SUPER_ADMIN",
            "ROLE_ADMIN",
            "admin"
    })
    void shouldRejectInvalidRole(String role)
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .claim("role", role)
                        .build()),
                "Invalid token role"
        );
    }

    @Test
    void shouldRejectNonStringRole()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .claim("role", 123)
                        .build()),
                "Invalid token role"
        );
    }

    @Test
    void shouldRejectMissingIssuedAt()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .issueTime(null)
                        .build()),
                "Token issuance is required"
        );
    }

    @Test
    void shouldRejectMissingNotBefore()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .notBeforeTime(null)
                        .build()),
                "Token validity start is required"
        );
    }

    @Test
    void shouldRejectMissingExpiration()
            throws Exception {

        assertRejected(
                sign(validClaims()
                        .expirationTime(null)
                        .build()),
                "Token expiration is required"
        );
    }

    @Test
    void shouldRejectInconsistentNotBefore()
            throws Exception {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        assertRejected(
                sign(validClaims()
                        .issueTime(Date.from(now))
                        .notBeforeTime(
                                Date.from(now.minusSeconds(1))
                        )
                        .expirationTime(
                                Date.from(now.plusSeconds(900))
                        )
                        .build()),
                "Invalid token validity start"
        );
    }

    @Test
    void shouldRejectExcessiveLifetime()
            throws Exception {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        assertRejected(
                sign(validClaims()
                        .issueTime(Date.from(now))
                        .notBeforeTime(Date.from(now))
                        .expirationTime(
                                Date.from(now.plusSeconds(901))
                        )
                        .build()),
                "Token lifetime exceeds limit"
        );
    }

    @Test
    void shouldRejectFutureIssuance()
            throws Exception {

        Instant future = Instant.now()
                .plusSeconds(120)
                .truncatedTo(ChronoUnit.SECONDS);

        assertRejected(
                sign(validClaims()
                        .issueTime(Date.from(future))
                        .notBeforeTime(Date.from(future))
                        .expirationTime(
                                Date.from(future.plusSeconds(900))
                        )
                        .build()),
                "Token issued in the future"
        );
    }

    @Test
    void shouldRejectMissingKeyIdentifier()
            throws Exception {

        assertRejected(
                sign(validClaims().build(), null),
                "Invalid key identifier"
        );
    }

    @Test
    void shouldRejectIncorrectKeyIdentifier()
            throws Exception {

        assertRejected(
                sign(
                        validClaims().build(),
                        "incorrect-key-id"
                ),
                "Invalid key identifier"
        );
    }

    @Test
    void shouldRejectMissingIssuedAtEvenWhenFallbackWouldBeValid()
            throws Exception {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        String token = sign(
                validClaims()
                        .issueTime(null)
                        .notBeforeTime(Date.from(now))
                        .expirationTime(
                                Date.from(now.plusSeconds(1))
                        )
                        .build()
        );

        assertRejected(
                token,
                "Token issuance is required"
        );
    }

    private void assertMalformedClaimRejected(
            String claim,
            Object value
    ) throws Exception {

        var payload = new java.util.HashMap<>(
                validClaims().build().toJSONObject()
        );

        payload.put(claim, value);

        var token = new com.nimbusds.jose.JWSObject(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(keyProvider.getKeyId())
                        .build(),
                new com.nimbusds.jose.Payload(payload)
        );

        token.sign(
                new RSASSASigner(
                        keyProvider.getPrivateKey()
                )
        );

        String serialized = token.serialize();

        assertTrue(
                com.nimbusds.jose.JWSObject
                        .parse(serialized)
                        .verify(
                                new RSASSAVerifier(
                                        keyProvider.getPublicKey()
                                )
                        )
        );

        assertThrows(
                org.springframework.security.oauth2.jwt
                        .JwtException.class,
                () -> decoder.decode(serialized)
        );
    }

    @Test
    void shouldRejectNumericSubject()
            throws Exception {

        assertMalformedClaimRejected("sub", 123);
    }

    @Test
    void shouldRejectNumericTokenIdentifier()
            throws Exception {

        assertMalformedClaimRejected("jti", 123);
    }

    @Test
    void shouldRejectArrayTokenIdentifier()
            throws Exception {

        assertMalformedClaimRejected(
                "jti",
                java.util.List.of(
                        UUID.randomUUID().toString()
                )
        );
    }

    @Test
    void shouldRejectBooleanTokenUse()
            throws Exception {

        assertMalformedClaimRejected(
                "token_use",
                true
        );
    }
}

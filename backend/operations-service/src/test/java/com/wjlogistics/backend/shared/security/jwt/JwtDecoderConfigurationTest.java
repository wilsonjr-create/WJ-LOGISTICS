package com.wjlogistics.backend.shared.security.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtDecoderConfigurationTest {

    private static final String ISSUER = "wjlogistics";

    private static final String AUDIENCE = "wjlogistics-api";

    private static final String SUBJECT =
            UUID.randomUUID().toString();

    private static KeyPair keyProvider;

    private static KeyPair alternativeKeyProvider;

    private static JwtDecoder decoder;

    @BeforeAll
    static void setUp() {

        keyProvider = OperationsJwtTestSupport.keyPair();

        alternativeKeyProvider = OperationsJwtTestSupport.generateKeyPair();

        JwtProperties properties = new JwtProperties(
                ISSUER,
                AUDIENCE,
                Duration.ofMinutes(15),
                Duration.ofSeconds(30)
        );

        decoder = new JwtDecoderConfiguration()
                .jwtDecoder(new RsaPublicKeyProvider((RSAPublicKey) keyProvider.getPublic()), properties);
    }

    private JWTClaimsSet.Builder validClaims() {

        Instant now = Instant.now();

        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(SUBJECT)
                .audience(AUDIENCE)
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .jwtID(UUID.randomUUID().toString())
                .claim("token_use", "access")
                .expirationTime(
                        Date.from(now.plusSeconds(900))
                )
                .claim("role", "ADMIN");
    }

    private String sign(
            JWTClaimsSet claims,
            KeyPair provider,
            JWSAlgorithm algorithm
    ) throws Exception {

        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(algorithm)
                        .keyID(new RsaPublicKeyProvider((RSAPublicKey) provider.getPublic()).getKeyId())
                        .build(),
                claims
        );

        token.sign(
                new RSASSASigner(
                        provider.getPrivate()
                )
        );

        return token.serialize();
    }

    private String sign(JWTClaimsSet claims)
            throws Exception {

        return sign(
                claims,
                keyProvider,
                JWSAlgorithm.RS256
        );
    }

    @Test
    void shouldCreateJwtDecoder() {

        assertNotNull(decoder);
    }

    @Test
    void shouldDecodeValidToken() throws Exception {

        Jwt token = decoder.decode(
                sign(validClaims().build())
        );

        assertEquals(SUBJECT, token.getSubject());
    }

    @Test
    void shouldPreserveIssuer() throws Exception {

        Jwt token = decoder.decode(
                sign(validClaims().build())
        );

        assertEquals(
                ISSUER,
                token.getClaimAsString("iss")
        );
    }

    @Test
    void shouldPreserveAudience() throws Exception {

        Jwt token = decoder.decode(
                sign(validClaims().build())
        );

        assertEquals(
                List.of(AUDIENCE),
                token.getAudience()
        );
    }

    @Test
    void shouldPreserveRole() throws Exception {

        Jwt token = decoder.decode(
                sign(validClaims().build())
        );

        assertEquals(
                "ADMIN",
                token.getClaimAsString("role")
        );
    }

    @Test
    void shouldRejectInvalidIssuer() throws Exception {

        String token = sign(
                validClaims()
                        .issuer("untrusted-issuer")
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingIssuer() throws Exception {

        String token = sign(
                validClaims()
                        .issuer(null)
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectInvalidAudience() throws Exception {

        String token = sign(
                validClaims()
                        .audience("another-api")
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingAudience() throws Exception {

        String token = sign(
                validClaims()
                        .audience(List.of())
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldAcceptExpectedAudienceAmongMultipleAudiences()
            throws Exception {

        String token = sign(
                validClaims()
                        .audience(
                                List.of(
                                        AUDIENCE,
                                        "another-api"
                                )
                        )
                        .build()
        );

        assertTrue(
                decoder.decode(token)
                        .getAudience()
                        .contains(AUDIENCE)
        );
    }

    @Test
    void shouldRejectExpiredToken() throws Exception {

        Instant now = Instant.now();

        String token = sign(
                validClaims()
                        .issueTime(
                                Date.from(now.minusSeconds(1000))
                        )
                        .notBeforeTime(
                                Date.from(now.minusSeconds(1000))
                        )
                        .expirationTime(
                                Date.from(now.minusSeconds(120))
                        )
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldAcceptExpirationWithinClockSkew()
            throws Exception {

        Instant now = Instant.now();

        String token = sign(
                validClaims()
                        .issueTime(
                                Date.from(now.minusSeconds(900))
                        )
                        .notBeforeTime(
                                Date.from(now.minusSeconds(900))
                        )
                        .expirationTime(
                                Date.from(now.minusSeconds(5))
                        )
                        .build()
        );

        assertDoesNotThrow(
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectMissingExpiration() throws Exception {

        String token = sign(
                validClaims()
                        .expirationTime(null)
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectTokenNotYetValid() throws Exception {

        Instant future = Instant.now().plusSeconds(120);

        String token = sign(
                validClaims()
                        .issueTime(Date.from(future))
                        .notBeforeTime(Date.from(future))
                        .expirationTime(
                                Date.from(future.plusSeconds(900))
                        )
                        .build()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldAcceptNotBeforeWithinClockSkew()
            throws Exception {

        Instant future = Instant.now().plusSeconds(5);

        String token = sign(
                validClaims()
                        .issueTime(Date.from(future))
                        .notBeforeTime(Date.from(future))
                        .expirationTime(
                                Date.from(future.plusSeconds(900))
                        )
                        .build()
        );

        assertDoesNotThrow(
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectDifferentSigningKey()
            throws Exception {

        String token = sign(
                validClaims().build(),
                alternativeKeyProvider,
                JWSAlgorithm.RS256
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectRs512Algorithm() throws Exception {

        String token = sign(
                validClaims().build(),
                keyProvider,
                JWSAlgorithm.RS512
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectUnsignedToken() {

        String token = new PlainJWT(
                validClaims().build()
        ).serialize();

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectTamperedSignature() throws Exception {

        String[] segments = sign(
                validClaims().build()
        ).split("\\.");

        char replacement =
                segments[2].charAt(0) == 'A' ? 'B' : 'A';

        String token =
                segments[0] + "."
                + segments[1] + "."
                + replacement
                + segments[2].substring(1);

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectTamperedPayload() throws Exception {

        String[] segments = sign(
                validClaims().build()
        ).split("\\.");

        String modifiedPayload =
                java.util.Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(
                                validClaims()
                                        .claim("role", "VIEWER")
                                        .build()
                                        .toString()
                                        .getBytes(
                                                java.nio.charset
                                                        .StandardCharsets.UTF_8
                                        )
                        );

        String token =
                segments[0] + "."
                + modifiedPayload + "."
                + segments[2];

        assertThrows(
                JwtException.class,
                () -> decoder.decode(token)
        );
    }

    @Test
    void shouldRejectMalformedToken() {

        assertThrows(
                JwtException.class,
                () -> decoder.decode("invalid.jwt.token")
        );
    }
}

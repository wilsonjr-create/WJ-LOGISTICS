package com.wjlogistics.backend.shared.security.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtEncoderConfigurationTest {

    private static RsaKeyProvider keyProvider;

    private static RsaKeyProvider alternativeKeyProvider;

    private static JwtEncoder encoder;

    private static final String SUBJECT =
            UUID.randomUUID().toString();

    private static final Instant ISSUED_AT =
            Instant.now().truncatedTo(ChronoUnit.SECONDS);

    private static final Instant EXPIRES_AT =
            ISSUED_AT.plusSeconds(900);

    @BeforeAll
    static void setUp() {

        keyProvider = new RsaKeyProvider(
                RsaTestKeySupport.keyPair()
        );

        alternativeKeyProvider = new RsaKeyProvider(
                RsaKeyManager.generate()
        );

        encoder = new JwtEncoderConfiguration()
                .jwtEncoder(keyProvider);
    }

    private JwtClaimsSet claims() {

        return JwtClaimsSet.builder()
                .issuer("wjlogistics")
                .subject(SUBJECT)
                .audience(List.of("wjlogistics-api"))
                .issuedAt(ISSUED_AT)
                .expiresAt(EXPIRES_AT)
                .claim("role", "ADMIN")
                .build();
    }

    private Jwt encodeToken() {

        JwsHeader header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .keyId(keyProvider.getKeyId())
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(
                        header,
                        claims()
                )
        );
    }

    @Test
    void shouldCreateJwtEncoder() {

        assertNotNull(encoder);
    }

    @Test
    void shouldGenerateNonEmptyToken() {

        assertFalse(
                encodeToken().getTokenValue().isBlank()
        );
    }

    @Test
    void shouldGenerateThreeJwtSegments() {

        assertEquals(
                3,
                encodeToken().getTokenValue().split("\\.").length
        );
    }

    @Test
    void shouldUseRs256Algorithm() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                JWSAlgorithm.RS256,
                token.getHeader().getAlgorithm()
        );
    }

    @Test
    void shouldIncludeExpectedKeyId() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                keyProvider.getKeyId(),
                token.getHeader().getKeyID()
        );
    }

    @Test
    void shouldIncludeExpectedIssuer() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                "wjlogistics",
                token.getJWTClaimsSet().getIssuer()
        );
    }

    @Test
    void shouldIncludeExpectedSubject() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                SUBJECT,
                token.getJWTClaimsSet().getSubject()
        );
    }

    @Test
    void shouldIncludeExpectedAudience() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                List.of("wjlogistics-api"),
                token.getJWTClaimsSet().getAudience()
        );
    }

    @Test
    void shouldIncludeExpectedIssuedAt() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                ISSUED_AT,
                token.getJWTClaimsSet()
                        .getIssueTime()
                        .toInstant()
        );
    }

    @Test
    void shouldIncludeExpectedExpiration() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                EXPIRES_AT,
                token.getJWTClaimsSet()
                        .getExpirationTime()
                        .toInstant()
        );
    }

    @Test
    void shouldIncludeExpectedRole() throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertEquals(
                "ADMIN",
                token.getJWTClaimsSet()
                        .getStringClaim("role")
        );
    }

    @Test
    void shouldVerifySignatureWithCorrectPublicKey()
            throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertTrue(
                token.verify(
                        new RSASSAVerifier(
                                keyProvider.getPublicKey()
                        )
                )
        );
    }

    @Test
    void shouldRejectSignatureWithDifferentPublicKey()
            throws Exception {

        SignedJWT token = SignedJWT.parse(
                encodeToken().getTokenValue()
        );

        assertFalse(
                token.verify(
                        new RSASSAVerifier(
                                alternativeKeyProvider.getPublicKey()
                        )
                )
        );
    }

    @Test
    void shouldRejectTamperedPayload() throws Exception {

        String[] segments = encodeToken()
                .getTokenValue()
                .split("\\.");

        char replacement =
                segments[1].charAt(0) == 'A' ? 'B' : 'A';

        String modifiedPayload =
                replacement + segments[1].substring(1);

        String tamperedToken =
                segments[0] + "."
                + modifiedPayload + "."
                + segments[2];

        SignedJWT token = SignedJWT.parse(tamperedToken);

        assertFalse(
                token.verify(
                        new RSASSAVerifier(
                                keyProvider.getPublicKey()
                        )
                )
        );
    }
}

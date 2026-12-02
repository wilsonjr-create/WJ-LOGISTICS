package com.wjlogistics.backend.shared.security.jwt;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRole;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceIntegrationTest {

    private static RsaKeyProvider keyProvider;

    private static JwtProperties properties;

    private static JwtTokenService service;

    private static JwtDecoder decoder;

    @BeforeAll
    static void setUp() {

        keyProvider = new RsaKeyProvider(
                RsaTestKeySupport.keyPair()
        );

        properties = new JwtProperties(
                "wjlogistics",
                "wjlogistics-api",
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                Duration.ofSeconds(30)
        );

        JwtEncoder encoder =
                new JwtEncoderConfiguration()
                        .jwtEncoder(keyProvider);

        decoder = new JwtDecoderConfiguration()
                .jwtDecoder(keyProvider, properties);

        service = new JwtTokenService(
                encoder,
                properties,
                keyProvider
        );
    }

    private User activeUser(UserRole role) {

        User user = new User(
                "Integration Test User",
                "integration@example.com",
                "integration-test-password-hash",
                role
        );

        user.activate();

        return user;
    }

    private Jwt generateAndDecode(User user) {

        Jwt issued = service.generateAccessToken(user);

        return decoder.decode(
                issued.getTokenValue()
        );
    }

    @Test
    void shouldGenerateAndDecodeRealAccessToken() {

        User user = activeUser(UserRole.ADMIN);

        Jwt token = generateAndDecode(user);

        assertEquals(
                user.getId().toString(),
                token.getSubject()
        );

        assertEquals(
                "access",
                token.getClaimAsString("token_use")
        );
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void shouldPreserveEveryUserRole(UserRole role) {

        Jwt token = generateAndDecode(
                activeUser(role)
        );

        assertEquals(
                role.name(),
                token.getClaimAsString("role")
        );
    }

    @Test
    void shouldPreserveIssuerAndAudience() {

        Jwt token = generateAndDecode(
                activeUser(UserRole.ADMIN)
        );

        assertEquals(
                properties.issuer(),
                token.getClaimAsString("iss")
        );

        assertEquals(
                List.of(properties.audience()),
                token.getAudience()
        );
    }

    @Test
    void shouldPreserveTokenLifetime() {

        Jwt token = generateAndDecode(
                activeUser(UserRole.ADMIN)
        );

        assertEquals(
                Duration.ofSeconds(
                        service.getAccessTokenExpiresIn()
                ),
                Duration.between(
                        token.getIssuedAt(),
                        token.getExpiresAt()
                )
        );
    }

    @Test
    void shouldPreserveNotBeforeTimestamp() {

        Jwt token = generateAndDecode(
                activeUser(UserRole.ADMIN)
        );

        assertEquals(
                token.getIssuedAt(),
                token.getNotBefore()
        );
    }

    @Test
    void shouldGenerateUniqueTokenIdentifiers() {

        User user = activeUser(UserRole.ADMIN);

        Jwt first = generateAndDecode(user);

        Jwt second = generateAndDecode(user);

        assertNotEquals(
                first.getId(),
                second.getId()
        );

        assertNotEquals(
                first.getTokenValue(),
                second.getTokenValue()
        );

        assertDoesNotThrow(
                () -> UUID.fromString(first.getId())
        );

        assertDoesNotThrow(
                () -> UUID.fromString(second.getId())
        );
    }

    @Test
    void shouldSignUsingRs256() throws Exception {

        Jwt issued = service.generateAccessToken(
                activeUser(UserRole.ADMIN)
        );

        SignedJWT signed = SignedJWT.parse(
                issued.getTokenValue()
        );

        assertEquals(
                JWSAlgorithm.RS256,
                signed.getHeader().getAlgorithm()
        );
    }

    @Test
    void shouldIncludeCorrectKeyIdentifier()
            throws Exception {

        Jwt issued = service.generateAccessToken(
                activeUser(UserRole.ADMIN)
        );

        SignedJWT signed = SignedJWT.parse(
                issued.getTokenValue()
        );

        assertEquals(
                keyProvider.getKeyId(),
                signed.getHeader().getKeyID()
        );
    }

    @Test
    void shouldVerifyRealCryptographicSignature()
            throws Exception {

        Jwt issued = service.generateAccessToken(
                activeUser(UserRole.ADMIN)
        );

        SignedJWT signed = SignedJWT.parse(
                issued.getTokenValue()
        );

        assertTrue(
                signed.verify(
                        new RSASSAVerifier(
                                keyProvider.getPublicKey()
                        )
                )
        );
    }

    @Test
    void shouldRejectTokenUsingUntrustedPublicKey() {

        RsaKeyProvider untrustedProvider =
                new RsaKeyProvider(
                        RsaKeyManager.generate()
                );

        JwtDecoder untrustedDecoder =
                new JwtDecoderConfiguration()
                        .jwtDecoder(
                                untrustedProvider,
                                properties
                        );

        Jwt issued = service.generateAccessToken(
                activeUser(UserRole.ADMIN)
        );

        assertThrows(
                JwtException.class,
                () -> untrustedDecoder.decode(
                        issued.getTokenValue()
                )
        );
    }

    @Test
    void shouldRejectTamperedSignature() {

        Jwt issued = service.generateAccessToken(
                activeUser(UserRole.ADMIN)
        );

        String[] segments = issued.getTokenValue()
                .split("\\.");

        char replacement =
                segments[2].charAt(0) == 'A' ? 'B' : 'A';

        String tampered =
                segments[0] + "."
                + segments[1] + "."
                + replacement
                + segments[2].substring(1);

        assertThrows(
                JwtException.class,
                () -> decoder.decode(tampered)
        );
    }

    @Test
    void shouldNotExposeSensitiveUserData()
            throws Exception {

        User user = activeUser(UserRole.ADMIN);

        Jwt issued = service.generateAccessToken(user);

        SignedJWT signed = SignedJWT.parse(
                issued.getTokenValue()
        );

        String payload = signed.getPayload().toString();

        assertFalse(payload.contains(user.getPasswordHash()));

        assertFalse(payload.contains(user.getEmail()));

        assertFalse(payload.contains(user.getFullName()));

        assertEquals(
                Set.of(
                        "iss",
                        "sub",
                        "aud",
                        "iat",
                        "nbf",
                        "exp",
                        "jti",
                        "role",
                        "token_use"
                ),
                signed.getJWTClaimsSet()
                        .getClaims()
                        .keySet()
        );
    }

    @Test
    void shouldRejectPendingVerificationUser() {

        User user = new User(
                "Pending User",
                "pending@example.com",
                "test-password-hash",
                UserRole.VIEWER
        );

        assertThrows(
                IllegalStateException.class,
                () -> service.generateAccessToken(user)
        );
    }

    @Test
    void shouldRejectSuspendedUser() {

        User user = activeUser(UserRole.ADMIN);

        user.suspend();

        assertThrows(
                IllegalStateException.class,
                () -> service.generateAccessToken(user)
        );
    }

    @Test
    void shouldRejectInactiveUser() {

        User user = activeUser(UserRole.ADMIN);

        user.deactivate();

        assertThrows(
                IllegalStateException.class,
                () -> service.generateAccessToken(user)
        );
    }

    @Test
    void shouldReflectUpdatedRoleInNewToken() {

        User user = activeUser(UserRole.ADMIN);

        Jwt first = generateAndDecode(user);

        user.changeRole(UserRole.VIEWER);

        Jwt second = generateAndDecode(user);

        assertEquals(
                "ADMIN",
                first.getClaimAsString("role")
        );

        assertEquals(
                "VIEWER",
                second.getClaimAsString("role")
        );
    }
}

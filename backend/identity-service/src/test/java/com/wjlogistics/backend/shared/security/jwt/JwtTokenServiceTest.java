package com.wjlogistics.backend.shared.security.jwt;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRole;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.mockito.ArgumentCaptor;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtEncodingException;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtTokenServiceTest {

    private JwtEncoder encoder;

    private RsaKeyProvider keyProvider;

    private JwtProperties properties;

    private JwtTokenService service;

    private Jwt encodedToken;

    @BeforeEach
    void setUp() {

        encoder = mock(JwtEncoder.class);

        keyProvider = mock(RsaKeyProvider.class);

        properties = new JwtProperties(
                "wjlogistics",
                "wjlogistics-api",
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                Duration.ofSeconds(30)
        );

        when(keyProvider.getKeyId())
                .thenReturn("test-key-id");

        encodedToken = mock(Jwt.class);

        when(encoder.encode(
                any(JwtEncoderParameters.class)
        )).thenReturn(encodedToken);

        service = new JwtTokenService(
                encoder,
                properties,
                keyProvider
        );
    }

    private User newUser(UserRole role) {

        return new User(
                "Test User",
                "test@example.com",
                "test-password-hash",
                role
        );
    }

    private User activeUser(UserRole role) {

        User user = newUser(role);

        user.activate();

        return user;
    }

    private JwtEncoderParameters captureParameters(
            User user
    ) {

        service.generateAccessToken(user);

        ArgumentCaptor<JwtEncoderParameters> captor =
                ArgumentCaptor.forClass(
                        JwtEncoderParameters.class
                );

        verify(encoder).encode(captor.capture());

        return captor.getValue();
    }

    private JwtClaimsSet captureClaims(User user) {

        return captureParameters(user).getClaims();
    }

    @Test
    void shouldReturnEncodedToken() {

        assertSame(
                encodedToken,
                service.generateAccessToken(
                        activeUser(UserRole.ADMIN)
                )
        );
    }

    @Test
    void shouldInvokeEncoderExactlyOnce() {

        service.generateAccessToken(
                activeUser(UserRole.ADMIN)
        );

        verify(encoder, times(1))
                .encode(any(JwtEncoderParameters.class));
    }

    @Test
    void shouldRejectNullUser() {

        assertThrows(
                NullPointerException.class,
                () -> service.generateAccessToken(null)
        );

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldRejectPendingVerificationUser() {

        User user = newUser(UserRole.ADMIN);

        assertThrows(
                IllegalStateException.class,
                () -> service.generateAccessToken(user)
        );

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldRejectInactiveUser() {

        User user = activeUser(UserRole.ADMIN);

        user.deactivate();

        assertThrows(
                IllegalStateException.class,
                () -> service.generateAccessToken(user)
        );

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldRejectSuspendedUser() {

        User user = activeUser(UserRole.ADMIN);

        user.suspend();

        assertThrows(
                IllegalStateException.class,
                () -> service.generateAccessToken(user)
        );

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldAcceptRestoredUser() {

        User user = activeUser(UserRole.ADMIN);

        user.suspend();

        user.restoreAccess();

        assertSame(
                encodedToken,
                service.generateAccessToken(user)
        );
    }

    @Test
    void shouldUseUserIdAsSubject() {

        User user = activeUser(UserRole.ADMIN);

        assertEquals(
                user.getId().toString(),
                captureClaims(user).getSubject()
        );
    }

    @Test
    void shouldUseConfiguredIssuer() {

        assertEquals(
                properties.issuer(),
                captureClaims(
                        activeUser(UserRole.ADMIN)
                ).getClaimAsString("iss")
        );
    }

    @Test
    void shouldUseConfiguredAudience() {

        assertEquals(
                List.of(properties.audience()),
                captureClaims(
                        activeUser(UserRole.ADMIN)
                ).getAudience()
        );
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void shouldIncludeExpectedUserRole(UserRole role) {

        assertEquals(
                role.name(),
                captureClaims(
                        activeUser(role)
                ).getClaimAsString("role")
        );
    }

    @Test
    void shouldIdentifyTokenAsAccessToken() {

        assertEquals(
                "access",
                captureClaims(
                        activeUser(UserRole.ADMIN)
                ).getClaimAsString("token_use")
        );
    }

    @Test
    void shouldGenerateValidUuidTokenIdentifier() {

        String tokenId = captureClaims(
                activeUser(UserRole.ADMIN)
        ).getId();

        assertNotNull(tokenId);

        assertDoesNotThrow(
                () -> UUID.fromString(tokenId)
        );
    }

    @Test
    void shouldGenerateUniqueTokenIdentifiers() {

        User user = activeUser(UserRole.ADMIN);

        service.generateAccessToken(user);

        service.generateAccessToken(user);

        ArgumentCaptor<JwtEncoderParameters> captor =
                ArgumentCaptor.forClass(
                        JwtEncoderParameters.class
                );

        verify(encoder, times(2))
                .encode(captor.capture());

        List<JwtEncoderParameters> parameters =
                captor.getAllValues();

        assertNotEquals(
                parameters.get(0).getClaims().getId(),
                parameters.get(1).getClaims().getId()
        );
    }

    @Test
    void shouldSetExpectedIssuedAt() {

        Instant before = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        Instant issuedAt = captureClaims(
                activeUser(UserRole.ADMIN)
        ).getIssuedAt();

        Instant after = Instant.now();

        assertNotNull(issuedAt);

        assertFalse(issuedAt.isBefore(before));

        assertFalse(issuedAt.isAfter(after));
    }

    @Test
    void shouldSetNotBeforeEqualToIssuedAt() {

        JwtClaimsSet claims = captureClaims(
                activeUser(UserRole.ADMIN)
        );

        assertEquals(
                claims.getIssuedAt(),
                claims.getNotBefore()
        );
    }

    @Test
    void shouldApplyConfiguredExpiration() {

        JwtClaimsSet claims = captureClaims(
                activeUser(UserRole.ADMIN)
        );

        assertEquals(
                properties.accessTokenTtl(),
                Duration.between(
                        claims.getIssuedAt(),
                        claims.getExpiresAt()
                )
        );
    }

    @Test
    void shouldReturnExpirationInSeconds() {

        assertEquals(
                900L,
                service.getAccessTokenExpiresIn()
        );
    }

    @Test
    void shouldRespectCustomTokenLifetime() {

        JwtProperties customProperties =
                new JwtProperties(
                        "custom-issuer",
                        "custom-api",
                        Duration.ofMinutes(5),
                        Duration.ofDays(7),
                        Duration.ofSeconds(15)
                );

        JwtTokenService customService =
                new JwtTokenService(
                        encoder,
                        customProperties,
                        keyProvider
                );

        assertEquals(
                300L,
                customService.getAccessTokenExpiresIn()
        );

        customService.generateAccessToken(
                activeUser(UserRole.VIEWER)
        );

        ArgumentCaptor<JwtEncoderParameters> captor =
                ArgumentCaptor.forClass(
                        JwtEncoderParameters.class
                );

        verify(encoder).encode(captor.capture());

        JwtClaimsSet claims =
                captor.getValue().getClaims();

        assertEquals(
                Duration.ofMinutes(5),
                Duration.between(
                        claims.getIssuedAt(),
                        claims.getExpiresAt()
                )
        );

        assertEquals(
                "custom-issuer",
                claims.getClaimAsString("iss")
        );

        assertEquals(
                List.of("custom-api"),
                claims.getAudience()
        );
    }

    @Test
    void shouldUseRs256Header() {

        JwtEncoderParameters parameters =
                captureParameters(
                        activeUser(UserRole.ADMIN)
                );

        assertEquals(
                org.springframework.security.oauth2.jose.jws.SignatureAlgorithm.RS256,
                parameters.getJwsHeader()
                        .getHeaders().get("alg")
        );
    }

    @Test
    void shouldIncludeExpectedKeyId() {

        JwtEncoderParameters parameters =
                captureParameters(
                        activeUser(UserRole.ADMIN)
                );

        assertEquals(
                "test-key-id",
                parameters.getJwsHeader()
                        .getHeaders().get("kid")
        );
    }

    @Test
    void shouldIncludeOnlyApprovedClaims() {

        JwtClaimsSet claims = captureClaims(
                activeUser(UserRole.ADMIN)
        );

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
                claims.getClaims().keySet()
        );
    }

    @Test
    void shouldNotExposeSensitiveUserData() {

        User user = activeUser(UserRole.ADMIN);

        JwtClaimsSet claims = captureClaims(user);

        assertFalse(
                claims.getClaims().containsValue(
                        user.getPasswordHash()
                )
        );

        assertFalse(
                claims.getClaims().containsValue(
                        user.getEmail()
                )
        );

        assertFalse(
                claims.getClaims().containsValue(
                        user.getFullName()
                )
        );
    }

    @Test
    void shouldPropagateEncodingFailure() {

        when(encoder.encode(
                any(JwtEncoderParameters.class)
        )).thenThrow(
                new JwtEncodingException(
                        "Signing failed"
                )
        );

        assertThrows(
                JwtEncodingException.class,
                () -> service.generateAccessToken(
                        activeUser(UserRole.ADMIN)
                )
        );
    }

    @Test
    void shouldRejectNullEncoder() {

        assertThrows(
                NullPointerException.class,
                () -> new JwtTokenService(
                        null,
                        properties,
                        keyProvider
                )
        );
    }

    @Test
    void shouldRejectNullProperties() {

        assertThrows(
                NullPointerException.class,
                () -> new JwtTokenService(
                        encoder,
                        null,
                        keyProvider
                )
        );
    }

    @Test
    void shouldRejectNullKeyProvider() {

        assertThrows(
                NullPointerException.class,
                () -> new JwtTokenService(
                        encoder,
                        properties,
                        null
                )
        );
    }
}

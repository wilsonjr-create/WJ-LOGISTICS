package com.wjlogistics.backend.shared.security.jwt;

import com.wjlogistics.backend.identity.domain.UserRole;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtInteroperabilityTest {

    private static RsaKeyProvider keyProvider;

    private static JwtProperties properties;

    private static JwtEncoder encoder;

    private static JwtDecoder decoder;

    private static final String SUBJECT =
            UUID.randomUUID().toString();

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

        encoder = new JwtEncoderConfiguration()
                .jwtEncoder(keyProvider);

        decoder = new JwtDecoderConfiguration()
                .jwtDecoder(keyProvider, properties);
    }

    private Jwt issueToken(
            JwtEncoder tokenEncoder,
            RsaKeyProvider provider,
            UserRole role,
            String issuer,
            String audience
    ) {

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(SUBJECT)
                .audience(List.of(audience))
                .issuedAt(now)
                .notBefore(now)
                .claim("token_use", "access")
                .expiresAt(
                        now.plus(properties.accessTokenTtl())
                )
                .id(UUID.randomUUID().toString())
                .claim("role", role.name())
                .build();

        JwsHeader header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .keyId(provider.getKeyId())
                .build();

        return tokenEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        );
    }

    private Jwt issueToken(UserRole role) {

        return issueToken(
                encoder,
                keyProvider,
                role,
                properties.issuer(),
                properties.audience()
        );
    }

    @Test
    void shouldCompleteTokenRoundTrip() {

        Jwt issued = issueToken(UserRole.ADMIN);

        Jwt decoded = decoder.decode(
                issued.getTokenValue()
        );

        assertEquals(
                issued.getTokenValue(),
                decoded.getTokenValue()
        );

        assertEquals(SUBJECT, decoded.getSubject());

        assertEquals(
                properties.issuer(),
                decoded.getClaimAsString("iss")
        );

        assertEquals(
                List.of(properties.audience()),
                decoded.getAudience()
        );
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void shouldPreserveEveryUserRole(UserRole role) {

        Jwt issued = issueToken(role);

        Jwt decoded = decoder.decode(
                issued.getTokenValue()
        );

        assertEquals(
                role.name(),
                decoded.getClaimAsString("role")
        );
    }

    @Test
    void shouldPreserveTokenIdentifier() {

        Jwt issued = issueToken(UserRole.MANAGER);

        Jwt decoded = decoder.decode(
                issued.getTokenValue()
        );

        assertNotNull(decoded.getId());

        assertEquals(
                issued.getId(),
                decoded.getId()
        );
    }

    @Test
    void shouldGenerateUniqueTokenIdentifiers() {

        Jwt first = decoder.decode(
                issueToken(UserRole.ADMIN)
                        .getTokenValue()
        );

        Jwt second = decoder.decode(
                issueToken(UserRole.ADMIN)
                        .getTokenValue()
        );

        assertNotEquals(
                first.getId(),
                second.getId()
        );
    }

    @Test
    void shouldPreserveConfiguredTokenLifetime() {

        Jwt decoded = decoder.decode(
                issueToken(UserRole.DRIVER)
                        .getTokenValue()
        );

        assertEquals(
                properties.accessTokenTtl(),
                Duration.between(
                        decoded.getIssuedAt(),
                        decoded.getExpiresAt()
                )
        );
    }

    @Test
    void shouldPreserveCryptographicHeaders() {

        Jwt decoded = decoder.decode(
                issueToken(UserRole.DISPATCHER)
                        .getTokenValue()
        );

        assertEquals(
                "RS256",
                decoded.getHeaders().get("alg")
        );

        assertEquals(
                keyProvider.getKeyId(),
                decoded.getHeaders().get("kid")
        );
    }

    @Test
    void shouldRejectTokenFromDifferentEncoderKey() {

        RsaKeyProvider otherProvider =
                new RsaKeyProvider(
                        RsaKeyManager.generate()
                );

        JwtEncoder otherEncoder =
                new JwtEncoderConfiguration()
                        .jwtEncoder(otherProvider);

        Jwt issued = issueToken(
                otherEncoder,
                otherProvider,
                UserRole.ADMIN,
                properties.issuer(),
                properties.audience()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        issued.getTokenValue()
                )
        );
    }

    @Test
    void shouldRejectSignedTokenWithIncorrectIssuer() {

        Jwt issued = issueToken(
                encoder,
                keyProvider,
                UserRole.ADMIN,
                "untrusted-issuer",
                properties.audience()
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        issued.getTokenValue()
                )
        );
    }

    @Test
    void shouldRejectSignedTokenWithIncorrectAudience() {

        Jwt issued = issueToken(
                encoder,
                keyProvider,
                UserRole.ADMIN,
                properties.issuer(),
                "untrusted-api"
        );

        assertThrows(
                JwtException.class,
                () -> decoder.decode(
                        issued.getTokenValue()
                )
        );
    }

    @Test
    void shouldWireCompleteJwtInfrastructureInSpring() {

        new ApplicationContextRunner()
                .withUserConfiguration(
                        JwtConfiguration.class,
                        RsaKeyConfiguration.class,
                        JwtEncoderConfiguration.class,
                        JwtDecoderConfiguration.class
                )
                .withPropertyValues(
                        "wjlogistics.security.jwt.issuer=wjlogistics",
                        "wjlogistics.security.jwt.audience=wjlogistics-api",
                        "wjlogistics.security.jwt.access-token-ttl=15m",
                        "wjlogistics.security.jwt.refresh-token-ttl=7d",
                        "wjlogistics.security.jwt.clock-skew=30s",
                        "wjlogistics.security.jwt.keys.private-key-path="
                                + RsaTestKeySupport.privateKeyPath(),
                        "wjlogistics.security.jwt.keys.public-key-path="
                                + RsaTestKeySupport.publicKeyPath()
                )
                .run(context -> {

                    assertNull(context.getStartupFailure());

                    JwtEncoder springEncoder =
                            context.getBean(JwtEncoder.class);

                    JwtDecoder springDecoder =
                            context.getBean(JwtDecoder.class);

                    RsaKeyProvider springProvider =
                            context.getBean(RsaKeyProvider.class);

                    Jwt issued = issueToken(
                            springEncoder,
                            springProvider,
                            UserRole.VIEWER,
                            properties.issuer(),
                            properties.audience()
                    );

                    Jwt decoded = springDecoder.decode(
                            issued.getTokenValue()
                    );

                    assertEquals(
                            SUBJECT,
                            decoded.getSubject()
                    );

                    assertEquals(
                            "VIEWER",
                            decoded.getClaimAsString("role")
                    );
                });
    }
}

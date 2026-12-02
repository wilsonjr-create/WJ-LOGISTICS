package com.wjlogistics.backend.shared.security.jwt;

import com.wjlogistics.backend.identity.domain.UserRole;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AccessTokenValidatorTest {

    private static final Instant NOW =
            Instant.parse("2026-01-01T12:00:00Z");

    private static final String KEY_ID =
            "trusted-key-id";

    private static final String SUBJECT =
            "123e4567-e89b-42d3-a456-426614174000";

    private static final String TOKEN_ID =
            "987e6543-e21b-42d3-a456-426614174001";

    private static final Clock CLOCK =
            Clock.fixed(NOW, ZoneOffset.UTC);

    private JwtProperties properties;

    private AccessTokenValidator validator;

    private Map<String, Object> claims;

    private Map<String, Object> headers;

    @BeforeEach
    void setUp() {

        properties = new JwtProperties(
                "wjlogistics",
                "wjlogistics-api",
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                Duration.ofSeconds(30)
        );

        validator = new AccessTokenValidator(
                properties,
                KEY_ID,
                CLOCK
        );

        claims = new HashMap<>();

        claims.put("iss", "wjlogistics");
        claims.put("aud", List.of("wjlogistics-api"));
        claims.put("sub", SUBJECT);
        claims.put("jti", TOKEN_ID);
        claims.put("role", "ADMIN");
        claims.put("token_use", "access");
        claims.put("iat", NOW);
        claims.put("nbf", NOW);
        claims.put("exp", NOW.plusSeconds(900));

        headers = new HashMap<>();

        headers.put("alg", "RS256");
        headers.put("kid", KEY_ID);
    }

    private Jwt token() {

        Jwt token = mock(Jwt.class);

        when(token.getClaims()).thenReturn(claims);

        when(token.getHeaders()).thenReturn(headers);

        when(token.getIssuedAt())
                .thenReturn((Instant) claims.get("iat"));

        when(token.getNotBefore())
                .thenReturn((Instant) claims.get("nbf"));

        when(token.getExpiresAt())
                .thenReturn((Instant) claims.get("exp"));

        return token;
    }

    private void assertValid() {

        OAuth2TokenValidatorResult result =
                validator.validate(token());

        assertFalse(
                result.hasErrors(),
                () -> result.getErrors().toString()
        );
    }

    private void assertInvalid(String description) {

        OAuth2TokenValidatorResult result =
                validator.validate(token());

        assertTrue(result.hasErrors());

        assertEquals(1, result.getErrors().size());

        var error = result.getErrors()
                .iterator().next();

        assertEquals(
                "invalid_token",
                error.getErrorCode()
        );

        assertEquals(
                description,
                error.getDescription()
        );
    }

    @Test
    void shouldAcceptValidAccessToken() {

        assertValid();
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void shouldAcceptEveryValidRole(UserRole role) {

        claims.put("role", role.name());

        assertValid();
    }

    @Test
    void shouldRejectNullToken() {

        assertThrows(
                NullPointerException.class,
                () -> validator.validate(null)
        );
    }

    @Test
    void shouldRejectMissingKeyId() {

        headers.remove("kid");

        assertInvalid("Invalid key identifier");
    }

    @Test
    void shouldRejectIncorrectKeyId() {

        headers.put("kid", "untrusted-key");

        assertInvalid("Invalid key identifier");
    }

    @Test
    void shouldRejectNonStringKeyId() {

        headers.put("kid", 123);

        assertInvalid("Invalid key identifier");
    }

    @Test
    void shouldRejectMissingTokenUse() {

        claims.remove("token_use");

        assertInvalid("Invalid token use");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "refresh",
            "id",
            "ACCESS",
            "",
            " access "
    })
    void shouldRejectIncorrectTokenUse(String value) {

        claims.put("token_use", value);

        assertInvalid("Invalid token use");
    }

    @Test
    void shouldRejectNonStringTokenUse() {

        claims.put("token_use", true);

        assertInvalid("Invalid token use");
    }

    @Test
    void shouldRejectMissingSubject() {

        claims.remove("sub");

        assertInvalid("Invalid token subject");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "invalid-uuid",
            "1-1-1-1-1",
            "123E4567-E89B-42D3-A456-426614174000",
            " 123e4567-e89b-42d3-a456-426614174000"
    })
    void shouldRejectInvalidSubject(String value) {

        claims.put("sub", value);

        assertInvalid("Invalid token subject");
    }

    @Test
    void shouldRejectNonStringSubject() {

        claims.put("sub", 123);

        assertInvalid("Invalid token subject");
    }

    @Test
    void shouldRejectMissingTokenIdentifier() {

        claims.remove("jti");

        assertInvalid("Invalid token identifier");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "invalid-uuid",
            "1-1-1-1-1",
            "987E6543-E21B-42D3-A456-426614174001",
            "987e6543-e21b-42d3-a456-426614174001 "
    })
    void shouldRejectInvalidTokenIdentifier(
            String value
    ) {

        claims.put("jti", value);

        assertInvalid("Invalid token identifier");
    }

    @Test
    void shouldRejectNonStringTokenIdentifier() {

        claims.put("jti", List.of(TOKEN_ID));

        assertInvalid("Invalid token identifier");
    }

    @Test
    void shouldRejectMissingRole() {

        claims.remove("role");

        assertInvalid("Invalid token role");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "admin",
            "SUPER_ADMIN",
            "ROLE_ADMIN",
            " ADMIN "
    })
    void shouldRejectInvalidRole(String value) {

        claims.put("role", value);

        assertInvalid("Invalid token role");
    }

    @Test
    void shouldRejectNonStringRole() {

        claims.put("role", List.of("ADMIN"));

        assertInvalid("Invalid token role");
    }

    @Test
    void shouldRejectMissingIssuedAt() {

        claims.remove("iat");

        assertInvalid("Token issuance is required");
    }

    @Test
    void shouldRejectMissingNotBefore() {

        claims.remove("nbf");

        assertInvalid("Token validity start is required");
    }

    @Test
    void shouldRejectMissingExpiration() {

        claims.remove("exp");

        assertInvalid("Token expiration is required");
    }

    @Test
    void shouldRejectNotBeforeEarlierThanIssuedAt() {

        claims.put("nbf", NOW.minusSeconds(1));

        assertInvalid("Invalid token validity start");
    }

    @Test
    void shouldRejectNotBeforeLaterThanIssuedAt() {

        claims.put("nbf", NOW.plusSeconds(1));

        assertInvalid("Invalid token validity start");
    }

    @Test
    void shouldRejectExpirationEqualToIssuedAt() {

        claims.put("exp", NOW);

        assertInvalid("Invalid token expiration");
    }

    @Test
    void shouldRejectExpirationBeforeIssuedAt() {

        claims.put("exp", NOW.minusSeconds(1));

        assertInvalid("Invalid token expiration");
    }

    @Test
    void shouldAcceptIssuanceWithinClockSkew() {

        Instant issuedAt = NOW.plusSeconds(29);

        claims.put("iat", issuedAt);
        claims.put("nbf", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(900));

        assertValid();
    }

    @Test
    void shouldAcceptIssuanceAtClockSkewBoundary() {

        Instant issuedAt = NOW.plusSeconds(30);

        claims.put("iat", issuedAt);
        claims.put("nbf", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(900));

        assertValid();
    }

    @Test
    void shouldRejectIssuanceBeyondClockSkew() {

        Instant issuedAt = NOW.plusSeconds(31);

        claims.put("iat", issuedAt);
        claims.put("nbf", issuedAt);
        claims.put("exp", issuedAt.plusSeconds(900));

        assertInvalid("Token issued in the future");
    }

    @Test
    void shouldAcceptShorterTokenLifetime() {

        claims.put("exp", NOW.plusSeconds(300));

        assertValid();
    }

    @Test
    void shouldAcceptMaximumTokenLifetime() {

        claims.put("exp", NOW.plusSeconds(900));

        assertValid();
    }

    @Test
    void shouldRejectExcessiveTokenLifetime() {

        claims.put("exp", NOW.plusSeconds(901));

        assertInvalid("Token lifetime exceeds limit");
    }

    @Test
    void shouldRespectCustomMaximumLifetime() {

        JwtProperties customProperties =
                new JwtProperties(
                        "wjlogistics",
                        "wjlogistics-api",
                        Duration.ofMinutes(5),
                        Duration.ofDays(7),
                        Duration.ofSeconds(30)
                );

        validator = new AccessTokenValidator(
                customProperties,
                KEY_ID,
                CLOCK
        );

        claims.put("exp", NOW.plusSeconds(300));

        assertValid();

        claims.put("exp", NOW.plusSeconds(301));

        assertInvalid("Token lifetime exceeds limit");
    }

    @Test
    void shouldRejectNullProperties() {

        assertThrows(
                NullPointerException.class,
                () -> new AccessTokenValidator(
                        null,
                        KEY_ID,
                        CLOCK
                )
        );
    }

    @Test
    void shouldRejectNullKeyId() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new AccessTokenValidator(
                        properties,
                        null,
                        CLOCK
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   "})
    void shouldRejectBlankKeyId(String value) {

        assertThrows(
                IllegalArgumentException.class,
                () -> new AccessTokenValidator(
                        properties,
                        value,
                        CLOCK
                )
        );
    }

    @Test
    void shouldRejectNullClock() {

        assertThrows(
                NullPointerException.class,
                () -> new AccessTokenValidator(
                        properties,
                        KEY_ID,
                        null
                )
        );
    }

    @Test
    void shouldSupportDefaultSystemClock() {

        AccessTokenValidator defaultValidator =
                new AccessTokenValidator(
                        properties,
                        KEY_ID
                );

        Instant now = Instant.now();

        claims.put("iat", now);
        claims.put("nbf", now);
        claims.put("exp", now.plusSeconds(900));

        assertFalse(
                defaultValidator.validate(token())
                        .hasErrors()
        );
    }
}

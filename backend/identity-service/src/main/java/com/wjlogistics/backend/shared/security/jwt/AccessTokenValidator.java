package com.wjlogistics.backend.shared.security.jwt;

import com.wjlogistics.backend.identity.domain.UserRole;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class AccessTokenValidator
        implements OAuth2TokenValidator<Jwt> {

    private final JwtProperties properties;

    private final String expectedKeyId;

    private final Clock clock;

    public AccessTokenValidator(
            JwtProperties properties,
            String expectedKeyId
    ) {

        this(
                properties,
                expectedKeyId,
                Clock.systemUTC()
        );
    }

    public AccessTokenValidator(
            JwtProperties properties,
            String expectedKeyId,
            Clock clock
    ) {

        this.properties = Objects.requireNonNull(
                properties,
                "JWT properties are required"
        );

        if (expectedKeyId == null
                || expectedKeyId.isBlank()) {

            throw new IllegalArgumentException(
                    "Key identifier is required"
            );
        }

        this.expectedKeyId = expectedKeyId;

        this.clock = Objects.requireNonNull(
                clock,
                "Clock is required"
        );
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {

        Objects.requireNonNull(
                token,
                "JWT is required"
        );

        if (!expectedKeyId.equals(
                token.getHeaders().get("kid")
        )) {

            return invalid("Invalid key identifier");
        }

        if (!"access".equals(
                token.getClaims().get("token_use")
        )) {

            return invalid("Invalid token use");
        }

        if (!isCanonicalUuid(
                token.getClaims().get("sub")
        )) {

            return invalid("Invalid token subject");
        }

        if (!isCanonicalUuid(
                token.getClaims().get("jti")
        )) {

            return invalid("Invalid token identifier");
        }

        if (!isValidRole(
                token.getClaims().get("role")
        )) {

            return invalid("Invalid token role");
        }

        Instant issuedAt = token.getIssuedAt();

        Instant notBefore = token.getNotBefore();

        Instant expiresAt = token.getExpiresAt();

        if (issuedAt == null) {

            return invalid("Token issuance is required");
        }

        if (notBefore == null) {

            return invalid("Token validity start is required");
        }

        if (expiresAt == null) {

            return invalid("Token expiration is required");
        }

        if (!issuedAt.equals(notBefore)) {

            return invalid("Invalid token validity start");
        }

        if (!expiresAt.isAfter(issuedAt)) {

            return invalid("Invalid token expiration");
        }

        Instant latestAllowedIssuance =
                clock.instant().plus(
                        properties.clockSkew()
                );

        if (issuedAt.isAfter(latestAllowedIssuance)) {

            return invalid("Token issued in the future");
        }

        Duration lifetime = Duration.between(
                issuedAt,
                expiresAt
        );

        if (lifetime.compareTo(
                properties.accessTokenTtl()
        ) > 0) {

            return invalid("Token lifetime exceeds limit");
        }

        return OAuth2TokenValidatorResult.success();
    }

    private static boolean isCanonicalUuid(
            Object value
    ) {

        if (!(value instanceof String text)) {

            return false;
        }

        try {

            return UUID.fromString(text)
                    .toString()
                    .equals(text);

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }

    private static boolean isValidRole(
            Object value
    ) {

        if (!(value instanceof String role)) {

            return false;
        }

        try {

            UserRole.valueOf(role);

            return true;

        } catch (IllegalArgumentException exception) {

            return false;
        }
    }

    private static OAuth2TokenValidatorResult invalid(
            String description
    ) {

        return OAuth2TokenValidatorResult.failure(
                new OAuth2Error(
                        "invalid_token",
                        description,
                        null
                )
        );
    }
}

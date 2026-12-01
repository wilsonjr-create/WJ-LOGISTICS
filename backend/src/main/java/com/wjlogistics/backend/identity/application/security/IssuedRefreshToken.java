package com.wjlogistics.backend.identity.application.security;

import java.time.Instant;
import java.util.Objects;

public record IssuedRefreshToken(
        String rawToken,
        Instant expiresAt
) {

    public IssuedRefreshToken {

        Objects.requireNonNull(rawToken, "Raw refresh token is required");

        Objects.requireNonNull(expiresAt, "Refresh token expiration is required");

        if (rawToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Raw refresh token must not be blank"
            );
        }
    }

    @Override
    public String toString() {
        return "IssuedRefreshToken[rawToken=REDACTED, expiresAt="
                + expiresAt + "]";
    }
}

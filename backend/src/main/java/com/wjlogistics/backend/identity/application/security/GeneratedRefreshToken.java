package com.wjlogistics.backend.identity.application.security;

import java.util.Objects;
import java.util.regex.Pattern;

public final class GeneratedRefreshToken {

    private static final Pattern HASH_PATTERN =
            Pattern.compile("^[a-f0-9]{64}$");

    private final String rawToken;

    private final String tokenHash;

    GeneratedRefreshToken(
            String rawToken,
            String tokenHash
    ) {

        this.rawToken = Objects.requireNonNull(
                rawToken,
                "Raw refresh token is required"
        );

        this.tokenHash = Objects.requireNonNull(
                tokenHash,
                "Refresh token hash is required"
        );

        if (!HASH_PATTERN.matcher(tokenHash).matches()) {

            throw new IllegalArgumentException(
                    "Invalid refresh token hash format"
            );
        }
    }

    public String rawToken() {
        return rawToken;
    }

    public String tokenHash() {
        return tokenHash;
    }

    @Override
    public String toString() {

        return "GeneratedRefreshToken["
                + "rawToken=REDACTED"
                + ", tokenHash=REDACTED"
                + "]";
    }
}

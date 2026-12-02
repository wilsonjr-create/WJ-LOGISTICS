package com.wjlogistics.backend.identity.application.security;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.regex.Pattern;

@Component
public final class RefreshTokenGenerator {

    private static final int ENTROPY_BYTES = 32;

    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("^[A-Za-z0-9_-]{43}$");

    private final SecureRandom secureRandom;

    public RefreshTokenGenerator() {
        this(new SecureRandom());
    }

    RefreshTokenGenerator(SecureRandom secureRandom) {

        this.secureRandom = Objects.requireNonNull(
                secureRandom,
                "Secure random generator is required"
        );
    }

    public GeneratedRefreshToken generate() {

        byte[] entropy = new byte[ENTROPY_BYTES];

        try {

            secureRandom.nextBytes(entropy);

            String rawToken = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(entropy);

            String tokenHash = hash(rawToken);

            return new GeneratedRefreshToken(
                    rawToken,
                    tokenHash
            );

        } finally {

            Arrays.fill(entropy, (byte) 0);
        }
    }

    public String hash(String rawToken) {

        Objects.requireNonNull(
                rawToken,
                "Raw refresh token is required"
        );

        if (!isCanonicalToken(rawToken)) {

            throw new IllegalArgumentException(
                    "Invalid refresh token format"
            );
        }

        byte[] tokenBytes =
                rawToken.getBytes(StandardCharsets.US_ASCII);

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            return HexFormat.of().formatHex(
                    digest.digest(tokenBytes)
            );

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable",
                    exception
            );

        } finally {

            Arrays.fill(tokenBytes, (byte) 0);
        }
    }

    private static boolean isCanonicalToken(String token) {

        if (!TOKEN_PATTERN.matcher(token).matches()) {
            return false;
        }

        byte[] decoded;

        try {

            decoded = Base64.getUrlDecoder().decode(token);

        } catch (IllegalArgumentException exception) {

            return false;
        }

        try {

            return decoded.length == ENTROPY_BYTES
                    && Base64.getUrlEncoder()
                            .withoutPadding()
                            .encodeToString(decoded)
                            .equals(token);

        } finally {

            Arrays.fill(decoded, (byte) 0);
        }
    }
}

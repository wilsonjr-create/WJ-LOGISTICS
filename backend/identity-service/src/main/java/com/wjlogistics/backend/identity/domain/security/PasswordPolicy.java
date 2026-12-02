package com.wjlogistics.backend.identity.domain.security;

import java.nio.charset.StandardCharsets;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 15;

    public static final int MAX_UTF8_BYTES = 72;

    private PasswordPolicy() {
    }

    public static void validate(String password) {

        if (password == null || password.isBlank()) {
            throw new IllegalArgumentException(
                    "Password is required");
        }

        if (!StandardCharsets.UTF_8.newEncoder().canEncode(password)) {
            throw new IllegalArgumentException(
                    "Password contains invalid Unicode characters");
        }

        int characterCount = password.codePointCount(
                0, password.length()
        );

        if (characterCount < MIN_LENGTH) {
            throw new IllegalArgumentException(
                    "Password must contain at least "
                            + MIN_LENGTH + " characters");
        }

        int byteCount = password.getBytes(
                StandardCharsets.UTF_8
        ).length;

        if (byteCount > MAX_UTF8_BYTES) {
            throw new IllegalArgumentException(
                    "Password cannot exceed "
                            + MAX_UTF8_BYTES + " UTF-8 bytes");
        }
    }
}

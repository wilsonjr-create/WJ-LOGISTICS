package com.wjlogistics.backend.identity.application.security;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

@Component
public class AuthenticationTimingGuard {

    private final PasswordService passwordService;

    private final String dummyPasswordHash;

    public AuthenticationTimingGuard(
            PasswordService passwordService
    ) {

        this.passwordService = Objects.requireNonNull(
                passwordService,
                "Password service is required"
        );

        byte[] randomBytes = new byte[32];

        new SecureRandom().nextBytes(randomBytes);

        try {

            String dummyPassword = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(randomBytes);

            this.dummyPasswordHash =
                    passwordService.hash(dummyPassword);

        } finally {

            java.util.Arrays.fill(randomBytes, (byte) 0);
        }
    }

    public void consumeVerificationTime(String rawPassword) {

        passwordService.matches(
                rawPassword,
                dummyPasswordHash
        );
    }
}

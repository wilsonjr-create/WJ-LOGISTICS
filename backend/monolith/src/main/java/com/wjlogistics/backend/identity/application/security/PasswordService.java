package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.domain.security.PasswordPolicy;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Pattern;

@Service
public class PasswordService {

    private static final Pattern BCRYPT_PATTERN =
            Pattern.compile(
                    "^\\$2[aby]\\$(\\d{2})\\$[./A-Za-z0-9]{53}$"
            );

    private static final int MIN_BCRYPT_COST = 4;

    private static final int MAX_BCRYPT_COST = 14;

    private final PasswordEncoder passwordEncoder;

    public PasswordService(PasswordEncoder passwordEncoder) {

        this.passwordEncoder = Objects.requireNonNull(
                passwordEncoder,
                "Password encoder is required"
        );
    }

    public String hash(String rawPassword) {

        PasswordPolicy.validate(rawPassword);

        String hash = passwordEncoder.encode(rawPassword);

        if (!isValidHash(hash)) {
            throw new IllegalStateException(
                    "Password encoder generated an invalid hash");
        }

        return hash;
    }

    public boolean matches(
            String rawPassword,
            String passwordHash
    ) {

        if (!isValidAuthenticationInput(rawPassword)
                || !isValidHash(passwordHash)) {
            return false;
        }

        try {
            return passwordEncoder.matches(
                    rawPassword,
                    passwordHash
            );
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public boolean needsUpgrade(String passwordHash) {

        if (!isValidHash(passwordHash)) {
            return false;
        }

        try {
            return passwordEncoder.upgradeEncoding(passwordHash);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private boolean isValidHash(String passwordHash) {

        if (passwordHash == null || passwordHash.length() != 60) {
            return false;
        }

        var matcher = BCRYPT_PATTERN.matcher(passwordHash);

        if (!matcher.matches()) {
            return false;
        }

        int cost = Integer.parseInt(matcher.group(1));

        return cost >= MIN_BCRYPT_COST
                && cost <= MAX_BCRYPT_COST;
    }

    private boolean isValidAuthenticationInput(
            String rawPassword
    ) {

        if (rawPassword == null || rawPassword.isBlank()) {
            return false;
        }

        if (rawPassword.length() > PasswordPolicy.MAX_UTF8_BYTES) {
            return false;
        }

        if (!StandardCharsets.UTF_8.newEncoder()
                .canEncode(rawPassword)) {
            return false;
        }

        return rawPassword.getBytes(
                StandardCharsets.UTF_8
        ).length <= PasswordPolicy.MAX_UTF8_BYTES;
    }
}

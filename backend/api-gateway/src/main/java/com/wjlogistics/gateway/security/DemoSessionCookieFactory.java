package com.wjlogistics.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.springframework.http.ResponseCookie;

public final class DemoSessionCookieFactory {

    public static final String COOKIE_NAME = "__Host-wj_demo";
    private static final long MAX_AGE_SECONDS = 1800;
    private final Clock clock;

    public DemoSessionCookieFactory() {
        this(Clock.systemUTC());
    }

    DemoSessionCookieFactory(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    public ResponseCookie create(String credential, Instant expiresAt) {
        if (credential == null ||
                !credential.matches("wj_demo_[A-Za-z0-9_-]{43}")) {
            throw new IllegalArgumentException("Invalid demo credential");
        }

        long remaining = Duration.between(
                clock.instant(), Objects.requireNonNull(expiresAt)
        ).getSeconds();

        if (remaining <= 0) {
            throw new IllegalArgumentException("Expired demo session");
        }

        return build(credential, Math.min(remaining, MAX_AGE_SECONDS));
    }

    public ResponseCookie clear() {
        return build("", 0);
    }

    private ResponseCookie build(String value, long seconds) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/")
                .maxAge(Duration.ofSeconds(seconds))
                .build();
    }
}

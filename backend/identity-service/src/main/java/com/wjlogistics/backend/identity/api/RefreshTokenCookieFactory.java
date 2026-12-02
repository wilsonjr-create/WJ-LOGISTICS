package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.security.IssuedRefreshToken;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;

@Component
public final class RefreshTokenCookieFactory {

    public static final String COOKIE_NAME =
            "__Secure-wj_refresh";

    public static final String COOKIE_PATH =
            "/api/v1/auth";

    private final Clock clock;

    public RefreshTokenCookieFactory() {
        this(Clock.systemUTC());
    }

    RefreshTokenCookieFactory(Clock clock) {

        this.clock = Objects.requireNonNull(
                clock,
                "Clock is required"
        );
    }

    public ResponseCookie create(IssuedRefreshToken token) {

        Objects.requireNonNull(
                token,
                "Issued refresh token is required"
        );

        Duration remaining = Duration.between(
                clock.instant(),
                token.expiresAt()
        );

        long remainingSeconds = remaining.getSeconds();

        if (remainingSeconds <= 0) {
            return clear();
        }

        return build(
                token.rawToken(),
                Duration.ofSeconds(remainingSeconds)
        );
    }

    public ResponseCookie clear() {

        return build("", Duration.ZERO);
    }

    private ResponseCookie build(
            String value,
            Duration maxAge
    ) {

        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Lax")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}

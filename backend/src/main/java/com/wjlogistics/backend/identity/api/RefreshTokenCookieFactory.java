package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.security.GeneratedRefreshToken;
import com.wjlogistics.backend.shared.security.jwt.JwtProperties;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Objects;

@Component
public final class RefreshTokenCookieFactory {

    public static final String COOKIE_NAME =
            "__Secure-wj_refresh";

    public static final String COOKIE_PATH =
            "/api/v1/auth";

    private final JwtProperties properties;

    public RefreshTokenCookieFactory(JwtProperties properties) {

        this.properties = Objects.requireNonNull(
                properties,
                "JWT properties are required"
        );
    }

    public ResponseCookie create(GeneratedRefreshToken token) {

        Objects.requireNonNull(
                token,
                "Generated refresh token is required"
        );

        return build(
                token.rawToken(),
                properties.refreshTokenTtl()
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

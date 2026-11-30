package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;

import java.util.Objects;

public record AuthenticationResult(
        AuthenticationResponse response,
        GeneratedRefreshToken refreshToken
) {

    public AuthenticationResult {

        Objects.requireNonNull(response, "Authentication response is required");
        Objects.requireNonNull(refreshToken, "Refresh token is required");
    }

    public String accessToken() {
        return response.accessToken();
    }

    public String tokenType() {
        return response.tokenType();
    }

    public long expiresIn() {
        return response.expiresIn();
    }

    public java.util.UUID userId() {
        return response.userId();
    }

    public String fullName() {
        return response.fullName();
    }

    public String email() {
        return response.email();
    }

    public com.wjlogistics.backend.identity.domain.UserRole role() {
        return response.role();
    }

    @Override
    public String toString() {
        return "AuthenticationResult[response=REDACTED, refreshToken=REDACTED]";
    }
}

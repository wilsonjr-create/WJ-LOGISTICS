package com.wjlogistics.backend.identity.application.dto;

import com.wjlogistics.backend.identity.domain.UserRole;

import java.util.UUID;

public record AuthenticationResponse(

        String accessToken,

        String tokenType,

        long expiresIn,

        UUID userId,

        String fullName,

        String email,

        UserRole role

) {

    @Override
    public String toString() {

        return "AuthenticationResponse[token=REDACTED]";
    }
}

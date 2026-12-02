package com.wjlogistics.backend.shared.security.jwt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@ConfigurationProperties(prefix = "wjlogistics.security.jwt")
@Validated
public record JwtProperties(

        @NotBlank
        String issuer,

        @NotBlank
        String audience,

        @NotNull
        Duration accessTokenTtl,

        @NotNull
        Duration refreshTokenTtl,

        @NotNull
        Duration clockSkew

) {

    public JwtProperties {

        if (accessTokenTtl == null
                || accessTokenTtl.compareTo(Duration.ofMinutes(1)) < 0
                || accessTokenTtl.compareTo(Duration.ofMinutes(30)) > 0) {

            throw new IllegalArgumentException(
                    "Access token TTL must be between 1 and 30 minutes"
            );
        }

        if (refreshTokenTtl == null
                || refreshTokenTtl.compareTo(Duration.ofHours(1)) < 0
                || refreshTokenTtl.compareTo(Duration.ofDays(30)) > 0) {

            throw new IllegalArgumentException(
                    "Refresh token TTL must be between 1 hour and 30 days"
            );
        }

        if (refreshTokenTtl.compareTo(accessTokenTtl) <= 0) {

            throw new IllegalArgumentException(
                    "Refresh token TTL must exceed access token TTL"
            );
        }

        if (clockSkew == null
                || clockSkew.isNegative()
                || clockSkew.compareTo(Duration.ofSeconds(60)) > 0) {

            throw new IllegalArgumentException(
                    "Clock skew must be between 0 and 60 seconds"
            );
        }
    }
}

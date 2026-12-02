package com.wjlogistics.backend.shared.security.jwt;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "wjlogistics.security.jwt")
public record JwtProperties(
        String issuer,
        String audience,
        Duration accessTokenTtl,
        Duration clockSkew
) {

    public JwtProperties {

        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT issuer is required");
        }

        if (audience == null || audience.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT audience is required");
        }

        if (accessTokenTtl == null
                || accessTokenTtl.compareTo(
                        Duration.ofMinutes(1)) < 0
                || accessTokenTtl.compareTo(
                        Duration.ofMinutes(30)) > 0) {

            throw new IllegalArgumentException(
                    "Access token TTL must be between 1 and 30 minutes");
        }

        if (clockSkew == null
                || clockSkew.isNegative()
                || clockSkew.compareTo(
                        Duration.ofSeconds(60)) > 0) {

            throw new IllegalArgumentException(
                    "Clock skew must be between 0 and 60 seconds");
        }
    }
}

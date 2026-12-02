package com.wjlogistics.backend.shared.security.jwt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class JwtPropertiesTest {

    private static final String PREFIX =
            "wjlogistics.security.jwt.";

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(JwtConfiguration.class)
                    .withPropertyValues(
                            PREFIX + "issuer=wjlogistics",
                            PREFIX + "audience=wjlogistics-api",
                            PREFIX + "access-token-ttl=15m",
                            PREFIX + "refresh-token-ttl=7d",
                            PREFIX + "clock-skew=30s"
                    );

    @Test
    void shouldLoadJwtConfiguration() {

        contextRunner.run(context -> {

            assertNull(context.getStartupFailure());

            var properties = context.getBean(JwtProperties.class);

            assertAll(
                    () -> assertEquals(
                            "wjlogistics",
                            properties.issuer()),
                    () -> assertEquals(
                            "wjlogistics-api",
                            properties.audience()),
                    () -> assertEquals(
                            Duration.ofMinutes(15),
                            properties.accessTokenTtl()),
                    () -> assertEquals(
                            Duration.ofDays(7),
                            properties.refreshTokenTtl()),
                    () -> assertEquals(
                            Duration.ofSeconds(30),
                            properties.clockSkew())
            );
        });
    }

    @Test
    void shouldAcceptCustomConfiguration() {

        contextRunner.withPropertyValues(
                PREFIX + "issuer=custom-issuer",
                PREFIX + "audience=custom-api",
                PREFIX + "access-token-ttl=10m",
                PREFIX + "refresh-token-ttl=14d",
                PREFIX + "clock-skew=15s"
        ).run(context -> {

            assertNull(context.getStartupFailure());

            var properties = context.getBean(JwtProperties.class);

            assertAll(
                    () -> assertEquals(
                            "custom-issuer",
                            properties.issuer()),
                    () -> assertEquals(
                            "custom-api",
                            properties.audience()),
                    () -> assertEquals(
                            Duration.ofMinutes(10),
                            properties.accessTokenTtl()),
                    () -> assertEquals(
                            Duration.ofDays(14),
                            properties.refreshTokenTtl()),
                    () -> assertEquals(
                            Duration.ofSeconds(15),
                            properties.clockSkew())
            );
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "59s", "31m", "-1m"})
    void shouldRejectInvalidAccessTokenTtl(String ttl) {

        contextRunner.withPropertyValues(
                PREFIX + "access-token-ttl=" + ttl
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "59m", "31d", "-1d"})
    void shouldRejectInvalidRefreshTokenTtl(String ttl) {

        contextRunner.withPropertyValues(
                PREFIX + "refresh-token-ttl=" + ttl
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1s", "61s"})
    void shouldRejectInvalidClockSkew(String skew) {

        contextRunner.withPropertyValues(
                PREFIX + "clock-skew=" + skew
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectBlankIssuer() {

        contextRunner.withPropertyValues(
                PREFIX + "issuer="
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectBlankAudience() {

        contextRunner.withPropertyValues(
                PREFIX + "audience="
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldAcceptMinimumAllowedValues() {

        contextRunner.withPropertyValues(
                PREFIX + "access-token-ttl=1m",
                PREFIX + "refresh-token-ttl=1h",
                PREFIX + "clock-skew=0s"
        ).run(context -> {

            assertNull(context.getStartupFailure());

            var properties = context.getBean(JwtProperties.class);

            assertEquals(
                    Duration.ofMinutes(1),
                    properties.accessTokenTtl());

            assertEquals(
                    Duration.ofHours(1),
                    properties.refreshTokenTtl());

            assertEquals(
                    Duration.ZERO,
                    properties.clockSkew());
        });
    }

    @Test
    void shouldAcceptMaximumAllowedValues() {

        contextRunner.withPropertyValues(
                PREFIX + "access-token-ttl=30m",
                PREFIX + "refresh-token-ttl=30d",
                PREFIX + "clock-skew=60s"
        ).run(context -> {

            assertNull(context.getStartupFailure());

            var properties = context.getBean(JwtProperties.class);

            assertEquals(
                    Duration.ofMinutes(30),
                    properties.accessTokenTtl());

            assertEquals(
                    Duration.ofDays(30),
                    properties.refreshTokenTtl());

            assertEquals(
                    Duration.ofSeconds(60),
                    properties.clockSkew());
        });
    }

    @Test
    void shouldRejectNullAccessTokenTtl() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtProperties(
                        "wjlogistics",
                        "wjlogistics-api",
                        null,
                        Duration.ofDays(7),
                        Duration.ofSeconds(30)
                )
        );
    }

    @Test
    void shouldRejectNullRefreshTokenTtl() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtProperties(
                        "wjlogistics",
                        "wjlogistics-api",
                        Duration.ofMinutes(15),
                        null,
                        Duration.ofSeconds(30)
                )
        );
    }

    @Test
    void shouldRejectNullClockSkew() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtProperties(
                        "wjlogistics",
                        "wjlogistics-api",
                        Duration.ofMinutes(15),
                        Duration.ofDays(7),
                        null
                )
        );
    }
}

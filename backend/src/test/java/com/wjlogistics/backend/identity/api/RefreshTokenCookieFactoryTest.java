package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.security.IssuedRefreshToken;
import com.wjlogistics.backend.identity.application.security.RefreshTokenGenerator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenCookieFactoryTest {

    private static final Instant NOW =
            Instant.parse("2026-01-01T00:00:00Z");

    private RefreshTokenCookieFactory factory;

    @BeforeEach
    void setUp() {

        factory = new RefreshTokenCookieFactory(
                Clock.fixed(NOW, ZoneOffset.UTC)
        );
    }

    private IssuedRefreshToken token(Instant expiration) {

        return new IssuedRefreshToken(
                new RefreshTokenGenerator().generate().rawToken(),
                expiration
        );
    }

    @Test
    void shouldCreateSecureHttpOnlyCookie() {

        var issued = token(NOW.plus(Duration.ofDays(7)));

        var cookie = factory.create(issued);

        assertEquals(RefreshTokenCookieFactory.COOKIE_NAME, cookie.getName());
        assertEquals(issued.rawToken(), cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());
        assertEquals("Lax", cookie.getSameSite());
        assertEquals(RefreshTokenCookieFactory.COOKIE_PATH, cookie.getPath());
        assertEquals(Duration.ofDays(7), cookie.getMaxAge());
        assertNull(cookie.getDomain());
    }

    @Test
    void shouldUseHostOnlyCookie() {

        var cookie = factory.create(
                token(NOW.plusSeconds(60))
        );

        assertNull(cookie.getDomain());
    }

    @Test
    void shouldClearCookieWithMatchingAttributes() {

        var cookie = factory.clear();

        assertEquals(RefreshTokenCookieFactory.COOKIE_NAME, cookie.getName());
        assertEquals("", cookie.getValue());
        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());
        assertEquals("Lax", cookie.getSameSite());
        assertEquals(RefreshTokenCookieFactory.COOKIE_PATH, cookie.getPath());
        assertEquals(Duration.ZERO, cookie.getMaxAge());
        assertNull(cookie.getDomain());
    }

    @Test
    void shouldRejectNullToken() {

        assertThrows(
                NullPointerException.class,
                () -> factory.create(null)
        );
    }

    @Test
    void shouldRejectNullClock() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenCookieFactory(null)
        );
    }

    @Test
    void shouldUseRemainingLifetimeInsteadOfOriginalTtl() {

        var cookie = factory.create(
                token(NOW.plusSeconds(120))
        );

        assertEquals(Duration.ofSeconds(120), cookie.getMaxAge());
    }

    @Test
    void shouldRoundRemainingLifetimeDown() {

        var cookie = factory.create(
                token(NOW.plusSeconds(10).plusMillis(999))
        );

        assertEquals(Duration.ofSeconds(10), cookie.getMaxAge());
    }

    @Test
    void shouldClearExpiredToken() {

        var cookie = factory.create(
                token(NOW.minusSeconds(60))
        );

        assertEquals("", cookie.getValue());
        assertEquals(Duration.ZERO, cookie.getMaxAge());
    }

    @Test
    void shouldClearTokenAtExactExpiration() {

        var cookie = factory.create(token(NOW));

        assertEquals("", cookie.getValue());
        assertEquals(Duration.ZERO, cookie.getMaxAge());
    }

    @Test
    void shouldClearTokenWithLessThanOneSecondRemaining() {

        var cookie = factory.create(
                token(NOW.plusMillis(999))
        );

        assertEquals("", cookie.getValue());
        assertEquals(Duration.ZERO, cookie.getMaxAge());
    }
}

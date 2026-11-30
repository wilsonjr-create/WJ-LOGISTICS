package com.wjlogistics.backend.identity.api;

import com.wjlogistics.backend.identity.application.security.RefreshTokenGenerator;
import com.wjlogistics.backend.shared.security.jwt.JwtProperties;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenCookieFactoryTest {

    private RefreshTokenCookieFactory factory;

    @BeforeEach
    void setUp() {

        JwtProperties properties = new JwtProperties(
                "wjlogistics",
                "wjlogistics-api",
                Duration.ofMinutes(15),
                Duration.ofDays(7),
                Duration.ofSeconds(30)
        );

        factory = new RefreshTokenCookieFactory(properties);
    }

    @Test
    void shouldCreateSecureHttpOnlyCookie() {

        var token = new RefreshTokenGenerator().generate();

        var cookie = factory.create(token);

        assertEquals(
                RefreshTokenCookieFactory.COOKIE_NAME,
                cookie.getName()
        );

        assertEquals(token.rawToken(), cookie.getValue());

        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());

        assertEquals("Lax", cookie.getSameSite());

        assertEquals(
                RefreshTokenCookieFactory.COOKIE_PATH,
                cookie.getPath()
        );

        assertEquals(Duration.ofDays(7), cookie.getMaxAge());

        assertNull(cookie.getDomain());
    }

    @Test
    void shouldUseHostOnlyCookie() {

        var cookie = factory.create(
                new RefreshTokenGenerator().generate()
        );

        assertNull(cookie.getDomain());
    }

    @Test
    void shouldClearCookieWithMatchingAttributes() {

        var cookie = factory.clear();

        assertEquals(
                RefreshTokenCookieFactory.COOKIE_NAME,
                cookie.getName()
        );

        assertEquals("", cookie.getValue());

        assertTrue(cookie.isHttpOnly());
        assertTrue(cookie.isSecure());

        assertEquals("Lax", cookie.getSameSite());

        assertEquals(
                RefreshTokenCookieFactory.COOKIE_PATH,
                cookie.getPath()
        );

        assertEquals(Duration.ZERO, cookie.getMaxAge());
    }

    @Test
    void shouldRejectNullToken() {

        assertThrows(
                NullPointerException.class,
                () -> factory.create(null)
        );
    }

    @Test
    void shouldRejectNullProperties() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenCookieFactory(null)
        );
    }
}

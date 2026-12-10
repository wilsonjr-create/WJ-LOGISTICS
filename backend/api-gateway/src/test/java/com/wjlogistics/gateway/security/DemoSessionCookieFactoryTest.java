package com.wjlogistics.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DemoSessionCookieFactoryTest {

    private static final Instant NOW =
            Instant.parse("2026-01-01T12:00:00Z");

    private static final String TOKEN =
            "wj_demo_" + "A".repeat(43);

    private final DemoSessionCookieFactory factory =
            new DemoSessionCookieFactory(
                    Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void createsHostBoundSecureCookie() {
        var cookie = factory.create(TOKEN, NOW.plusSeconds(1800));
        assertEquals("__Host-wj_demo", cookie.getName());
        assertEquals(TOKEN, cookie.getValue());
        assertTrue(cookie.isSecure());
        assertTrue(cookie.isHttpOnly());
        assertEquals("Strict", cookie.getSameSite());
        assertEquals("/", cookie.getPath());
        assertNull(cookie.getDomain());
        assertEquals(Duration.ofMinutes(30), cookie.getMaxAge());
    }

    @Test
    void respectsRemainingLease() {
        assertEquals(Duration.ofSeconds(17),
                factory.create(TOKEN, NOW.plusMillis(17999)).getMaxAge());
    }

    @Test
    void capsUnexpectedFutureExpiration() {
        assertEquals(Duration.ofMinutes(30),
                factory.create(TOKEN, NOW.plusSeconds(7200)).getMaxAge());
    }

    @Test
    void rejectsExpiredAndSubsecondSessions() {
        for (var expiry : new Instant[]{
                NOW.minusSeconds(1), NOW, NOW.plusMillis(999)}) {
            assertThrows(IllegalArgumentException.class,
                    () -> factory.create(TOKEN, expiry));
        }
    }

    @Test
    void rejectsMalformedAndPrivateCredentials() {
        for (String token : new String[]{
                null, "", "private.jwt.token", "wj_demo_short",
                TOKEN + "; Domain=example.com", TOKEN + "\r\n"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> factory.create(token, NOW.plusSeconds(60)));
        }
    }

    @Test
    void clearsCookieWithoutChangingSecurityAttributes() {
        var cookie = factory.clear();
        assertEquals("__Host-wj_demo", cookie.getName());
        assertEquals("", cookie.getValue());
        assertEquals(Duration.ZERO, cookie.getMaxAge());
        assertTrue(cookie.isSecure());
        assertTrue(cookie.isHttpOnly());
        assertEquals("Strict", cookie.getSameSite());
        assertEquals("/", cookie.getPath());
        assertNull(cookie.getDomain());
    }

    @Test
    void validatesClockAndExpiration() {
        assertThrows(NullPointerException.class,
                () -> new DemoSessionCookieFactory(null));
        assertThrows(NullPointerException.class,
                () -> factory.create(TOKEN, null));
        assertNotNull(new DemoSessionCookieFactory().clear());
    }
}

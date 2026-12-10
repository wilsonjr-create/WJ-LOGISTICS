package com.wjlogistics.gateway.security;

import java.time.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoAdmissionResponseFactoryTest {

    private static final Instant NOW =
            Instant.parse("2026-01-01T12:00:00Z");
    private static final String ID =
            "12345678-1234-1234-1234-123456789abc";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String CREATED = NOW.toString();
    private static final String EXPIRES = NOW.plusSeconds(1800).toString();

    private final DemoAdmissionResponseFactory factory =
            new DemoAdmissionResponseFactory(
                    Clock.fixed(NOW, ZoneOffset.UTC));

    private ResponseEntity<?> valid() {
        return factory.create(ID, CREATED, EXPIRES, TOKEN, "Bearer");
    }

    private void rejected(ResponseEntity<?> response) {
        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertEquals(Map.of("error", "invalid_demo_response"),
                response.getBody());
        assertNull(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertEquals("no-store", response.getHeaders().getCacheControl());
        assertFalse(response.getBody().toString().contains(TOKEN));
    }

    @Test void exposesOnlySessionMetadata() {
        var response = valid();
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(new DemoAdmissionResponseFactory.SessionMetadata(
                ID, CREATED, EXPIRES), response.getBody());
        assertFalse(response.getBody().toString().contains(TOKEN));
    }

    @Test void sendsCredentialOnlyThroughSecureCookie() {
        String cookie = valid().getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("__Host-wj_demo=" + TOKEN + ";"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("Secure"));
        assertTrue(cookie.contains("SameSite=Strict"));
        assertTrue(cookie.contains("Max-Age=1800"));
        assertFalse(cookie.contains("Domain="));
    }

    @Test void preventsResponseCaching() {
        var headers = valid().getHeaders();
        assertEquals("no-store", headers.getCacheControl());
        assertEquals("no-cache", headers.getFirst(HttpHeaders.PRAGMA));
        assertEquals("nosniff", headers.getFirst("X-Content-Type-Options"));
        assertEquals(MediaType.APPLICATION_JSON, headers.getContentType());
    }

    @Test void rejectsMalformedWorkspace() {
        rejected(factory.create("invalid", CREATED, EXPIRES, TOKEN, "Bearer"));
        rejected(factory.create("1-1-1-1-1", CREATED, EXPIRES, TOKEN, "Bearer"));
    }

    @Test void rejectsInvalidTimestamps() {
        rejected(factory.create(ID, "invalid", EXPIRES, TOKEN, "Bearer"));
        rejected(factory.create(ID, CREATED, "invalid", TOKEN, "Bearer"));
        rejected(factory.create(ID, CREATED, NOW.plusSeconds(3600).toString(),
                TOKEN, "Bearer"));
    }

    @Test void rejectsExpiredAndFutureSessions() {
        rejected(factory.create(ID, NOW.minusSeconds(1800).toString(),
                CREATED, TOKEN, "Bearer"));
        rejected(factory.create(ID, NOW.plusSeconds(1).toString(),
                NOW.plusSeconds(1801).toString(), TOKEN, "Bearer"));
    }

    @Test void rejectsInvalidCredentialsAndTokenTypes() {
        rejected(factory.create(ID, CREATED, EXPIRES, "private.jwt.token", "Bearer"));
        rejected(factory.create(ID, CREATED, EXPIRES, TOKEN, "Basic"));
    }

    @Test void rejectsMissingFields() {
        rejected(factory.create(null, CREATED, EXPIRES, TOKEN, "Bearer"));
        rejected(factory.create(ID, null, EXPIRES, TOKEN, "Bearer"));
        rejected(factory.create(ID, CREATED, null, TOKEN, "Bearer"));
        rejected(factory.create(ID, CREATED, EXPIRES, null, "Bearer"));
        rejected(factory.create(ID, CREATED, EXPIRES, TOKEN, null));
    }
}

package com.wjlogistics.gateway.security;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class DemoBrowserSessionHandlerTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String PAIR = "__Host-wj_demo=" + TOKEN;

    private static final DemoAdmissionResponseFactory.SessionMetadata META =
            new DemoAdmissionResponseFactory.SessionMetadata(
                    "12345678-1234-1234-1234-123456789abc",
                    "2026-01-01T12:00:00Z",
                    "2026-01-01T12:30:00Z");

    private final AtomicInteger queries = new AtomicInteger();
    private final AtomicInteger revocations = new AtomicInteger();

    private ResponseEntity<?> queryResult = ResponseEntity.ok(META);
    private ResponseEntity<?> revokeResult = ResponseEntity.noContent().build();

    private final DemoBrowserSessionHandler handler =
            new DemoBrowserSessionHandler(ORIGIN, token -> {
                assertEquals(TOKEN, token);
                queries.incrementAndGet();
                return Mono.just(queryResult);
            }, token -> {
                assertEquals(TOKEN, token);
                revocations.incrementAndGet();
                return Mono.just(revokeResult);
            });

    private HttpHeaders headers() {
        var h = new HttpHeaders();
        h.setOrigin(ORIGIN);
        h.set("X-WJ-Demo-Request", "1");
        h.set(HttpHeaders.COOKIE, PAIR);
        return h;
    }

    private ResponseEntity<?> send(HttpMethod method, HttpHeaders h) {
        return handler.handle(method, h).block(Duration.ofSeconds(2));
    }

    private void safe(ResponseEntity<?> r, int status) {
        assertEquals(status, r.getStatusCode().value());
        assertEquals("no-store", r.getHeaders().getCacheControl());
        assertNull(r.getHeaders().getFirst("X-Upstream-Secret"));
        assertNull(r.getHeaders().getFirst(HttpHeaders.LOCATION));
        assertFalse(String.valueOf(r.getBody()).contains(TOKEN));
    }

    private void cleared(ResponseEntity<?> r, int status) {
        safe(r, status);
        String cookie = r.getHeaders().getFirst(HttpHeaders.SET_COOKIE);
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("__Host-wj_demo=;"));
        assertTrue(cookie.contains("Max-Age=0"));
        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("Secure"));
        assertTrue(cookie.contains("SameSite=Strict"));
        assertFalse(cookie.contains(TOKEN));
    }

    private void untouched(ResponseEntity<?> r, int status) {
        safe(r, status);
        assertNull(r.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
    }

    @Test void queriesActiveSession() {
        var r = send(HttpMethod.GET, headers());
        untouched(r, 200);
        assertEquals(META, r.getBody());
        assertEquals(1, queries.get());
        assertEquals(0, revocations.get());
    }

    @Test void revokesAndClearsCookie() {
        var r = send(HttpMethod.DELETE, headers());
        cleared(r, 204);
        assertNull(r.getBody());
        assertEquals(1, revocations.get());
        assertEquals(0, queries.get());
    }

    @Test void clearsInvalidSessionOnQuery() {
        queryResult = ResponseEntity.status(401).body(TOKEN);
        cleared(send(HttpMethod.GET, headers()), 401);
        assertEquals(1, queries.get());
    }

    @Test void clearsAlreadyInvalidSessionOnDelete() {
        revokeResult = ResponseEntity.status(401).body(TOKEN);
        cleared(send(HttpMethod.DELETE, headers()), 204);
        assertEquals(1, revocations.get());
    }

    @Test void handlesMissingSessionLocally() {
        var h = headers();
        h.remove(HttpHeaders.COOKIE);
        untouched(send(HttpMethod.GET, h), 401);
        cleared(send(HttpMethod.DELETE, h), 204);
        assertEquals(0, queries.get() + revocations.get());
    }

    @Test void preservesCookieDuringServerOutage() {
        queryResult = ResponseEntity.status(503).body(TOKEN);
        revokeResult = queryResult;
        var r = send(HttpMethod.DELETE, headers());
        untouched(r, 503);
        assertEquals("30", r.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        untouched(send(HttpMethod.GET, headers()), 503);
    }

    @Test void preservesCookieDuringInvalidResponse() {
        revokeResult = ResponseEntity.status(502).body(TOKEN);
        untouched(send(HttpMethod.DELETE, headers()), 502);
        queryResult = ResponseEntity.ok(Map.of("credential",TOKEN));
        untouched(send(HttpMethod.GET, headers()), 502);
    }

    @Test void rejectsCrossOriginAndMissingCsrf() {
        var h = headers();
        h.setOrigin("https://other.example.com");
        untouched(send(HttpMethod.GET, h), 403);
        untouched(send(HttpMethod.DELETE, h), 403);
        h = headers();
        h.remove("X-WJ-Demo-Request");
        untouched(send(HttpMethod.DELETE, h), 403);
        assertEquals(0, queries.get() + revocations.get());
    }

    @Test void rejectsMalformedAndDuplicateCredentials() {
        var h = headers();
        h.set(HttpHeaders.COOKIE, PAIR + "; " + PAIR);
        untouched(send(HttpMethod.DELETE, h), 400);
        h.set(HttpHeaders.COOKIE, "__Host-wj_demo=invalid");
        untouched(send(HttpMethod.GET, h), 400);
        assertEquals(0, queries.get() + revocations.get());
    }

    @Test void rejectsPrivateAuthenticationAndWrongMethod() {
        var h = headers();
        h.setBearerAuth("private.jwt.token");
        untouched(send(HttpMethod.GET, h), 403);
        untouched(send(HttpMethod.POST, headers()), 405);
        assertEquals(0, queries.get() + revocations.get());
    }

    @Test void sanitizesFailureAndEmptyResponse() {
        var failing = new DemoBrowserSessionHandler(ORIGIN,
                token -> Mono.error(new IllegalStateException(TOKEN)),
                token -> Mono.empty());
        untouched(failing.handle(HttpMethod.GET, headers()).block(), 502);
        untouched(failing.handle(HttpMethod.DELETE, headers()).block(), 502);
    }

    @Test void constructsDefaultHandler() {
        assertNotNull(new DemoBrowserSessionHandler(ORIGIN));
    }
}

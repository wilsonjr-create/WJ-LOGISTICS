package com.wjlogistics.gateway.security;

import java.net.*;
import java.time.Duration;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class DemoPeerAdmissionFilterTest {

    private final AtomicLong clock = new AtomicLong();
    private final AtomicInteger calls = new AtomicInteger();
    private final DemoPeerAdmissionFilter filter =
            new DemoPeerAdmissionFilter(new DemoPeerRateLimiter(clock::get, 2));

    private InetSocketAddress peer(int n, int port) {
        return new InetSocketAddress("127.0.0." + n, port);
    }

    private MockServerWebExchange execute(InetSocketAddress address, String fake) {
        var request = MockServerHttpRequest.post("/api/demo/v1/session")
                .header("X-Forwarded-For", fake)
                .header("X-Real-IP", fake)
                .header("Forwarded", "for=" + fake);
        if (address != null) request.remoteAddress(address);
        var exchange = MockServerWebExchange.from(request.build());
        filter.filter(exchange, e -> {
            calls.incrementAndGet();
            return Mono.empty();
        }).block(Duration.ofSeconds(2));
        return exchange;
    }

    private void exhaust() {
        for (int i = 0; i < 3; i++) execute(peer(1, 5000+i), "192.0.2.1");
    }

    @Test void rejectsFourthAttemptWithSecureHeaders() {
        exhaust();
        var r = execute(peer(1, 6000), "192.0.2.1").getResponse();
        assertEquals(3, calls.get());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, r.getStatusCode());
        assertEquals("60", r.getHeaders().getFirst("Retry-After"));
        assertEquals("no-store", r.getHeaders().getCacheControl());
        assertEquals("no-cache", r.getHeaders().getFirst("Pragma"));
        assertEquals("nosniff", r.getHeaders().getFirst("X-Content-Type-Options"));
        assertEquals("{\"error\":\"demo_peer_rate_limit_exceeded\"}",
                r.getBodyAsString().block(Duration.ofSeconds(2)));
    }

    @Test void isolatesDifferentPeers() {
        exhaust();
        execute(peer(2, 5000), "192.0.2.1");
        assertEquals(4, calls.get());
    }

    @Test void ignoresForgedForwardingHeaders() {
        exhaust();
        var r = execute(peer(1, 9000), "198.51.100.42").getResponse();
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, r.getStatusCode());
        assertEquals(3, calls.get());
    }

    @Test void rejectsMissingSocketAddress() {
        var r = execute(null, "192.0.2.1").getResponse();
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
        assertNull(r.getHeaders().getFirst("Retry-After"));
        assertEquals(0, calls.get());
    }

    @Test void rejectsUnresolvedSocketAddress() {
        var r = execute(InetSocketAddress.createUnresolved("invalid.test", 5000),
                "192.0.2.1").getResponse();
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
        assertEquals(0, calls.get());
    }

    @Test void admitsAgainAfterWindowExpiration() {
        exhaust();
        clock.set(DemoPeerRateLimiter.WINDOW);
        execute(peer(1, 5000), "192.0.2.1");
        assertEquals(4, calls.get());
        assertDoesNotThrow(() -> new DemoPeerAdmissionFilter());
    }
}
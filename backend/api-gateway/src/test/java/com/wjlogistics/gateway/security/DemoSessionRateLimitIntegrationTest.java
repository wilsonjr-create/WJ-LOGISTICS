package com.wjlogistics.gateway.security;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoSessionRateLimitIntegrationTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String PATH = "/api/demo/v1/session";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);

    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer upstream;
    private DemoSessionHttpClient client;
    private DemoBrowserSessionHandler handler;

    @BeforeEach void start() throws Exception {

        upstream = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0);

        upstream.createContext(PATH, exchange -> {
            try {
                calls.incrementAndGet();

                var headers = exchange.getResponseHeaders();

                headers.set("Content-Type", "application/json");
                headers.set("Retry-After", "99999999");
                headers.set("Set-Cookie", "untrusted=" + TOKEN);
                headers.set("X-Upstream-Secret", TOKEN);
                headers.set("Location", "/untrusted");

                byte[] body = TOKEN.getBytes(StandardCharsets.UTF_8);

                exchange.sendResponseHeaders(429, body.length);
                exchange.getResponseBody().write(body);

            } finally {
                exchange.close();
            }
        });

        upstream.start();

        client = new DemoSessionHttpClient(URI.create(
                "http://127.0.0.1:"
                + upstream.getAddress().getPort() + PATH));

        handler = new DemoBrowserSessionHandler(
                ORIGIN, client::current, client::revoke);
    }

    @AfterEach void stop() {
        if (upstream != null) upstream.stop(0);
    }

    private HttpHeaders headers() {
        var h = new HttpHeaders();

        h.setOrigin(ORIGIN);
        h.set("X-WJ-Demo-Request", "1");
        h.set(HttpHeaders.COOKIE, "__Host-wj_demo=" + TOKEN);

        return h;
    }

    private void verify(ResponseEntity<?> response) {
        assertNotNull(response);
        assertEquals(429, response.getStatusCode().value());

        assertEquals(Map.of("error", "demo_rate_limit_exceeded"),
                response.getBody());

        assertEquals("60",
                response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));

        assertEquals("no-store",
                response.getHeaders().getCacheControl());

        assertNull(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertNull(response.getHeaders().getFirst(HttpHeaders.LOCATION));
        assertNull(response.getHeaders().getFirst("X-Upstream-Secret"));

        assertEquals(1, calls.get());
    }

    @Test void queryClientSanitizesRateLimit() {
        verify(client.current(TOKEN).block(Duration.ofSeconds(10)));
    }

    @Test void revokeClientDoesNotRetryAutomatically() {
        verify(client.revoke(TOKEN).block(Duration.ofSeconds(10)));
    }

    @Test void browserQueryPreservesCookie() {
        verify(handler.handle(HttpMethod.GET, headers())
                .block(Duration.ofSeconds(10)));
    }

    @Test void browserRevocationPreservesCookie() {
        verify(handler.handle(HttpMethod.DELETE, headers())
                .block(Duration.ofSeconds(10)));
    }
}

package com.wjlogistics.gateway.security;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoAdmissionHttpClientTest {

    private static final String PATH = "/api/demo/v1/session";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String ID =
            "12345678-1234-1234-1234-123456789abc";

    private HttpServer server;
    private DemoAdmissionHttpClient client;
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicReference<String> request = new AtomicReference<>();

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        client = new DemoAdmissionHttpClient(URI.create(
                "http://127.0.0.1:" + server.getAddress().getPort() + PATH));
    }

    @AfterEach void stop() {
        server.stop(0);
    }

    private String json() {
        Instant now = Instant.now().minusSeconds(1);
        return """
                {"workspaceId":"%s","createdAt":"%s",
                "expiresAt":"%s","credential":"%s","tokenType":"Bearer"}
                """.formatted(ID, now, now.plusSeconds(1800), TOKEN);
    }

    private void serve(int status, String type, String body) {
        server.createContext(PATH, exchange -> {
            try {
                calls.incrementAndGet();
                var headers = exchange.getRequestHeaders();

                request.set(exchange.getRequestMethod() + "|"
                        + exchange.getRequestURI() + "|"
                        + headers.containsKey("Authorization") + "|"
                        + headers.containsKey("Cookie") + "|"
                        + headers.containsKey("X-WJ-Demo-Internal-Key") + "|"
                        + exchange.getRequestBody().readAllBytes().length);

                var response = exchange.getResponseHeaders();

                if (type != null) response.set("Content-Type", type);

                response.set("Set-Cookie", "untrusted=" + TOKEN);
                response.set("X-Upstream-Secret", TOKEN);
                response.set("Location", "/trap");

                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } finally {
                exchange.close();
            }
        });
    }

    private ResponseEntity<?> admit() {
        return client.admit().block(Duration.ofSeconds(10));
    }

    private void rejected(ResponseEntity<?> response,
                          HttpStatus status, String error) {
        assertEquals(status, response.getStatusCode());
        assertEquals(Map.of("error", error), response.getBody());
        assertNull(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE));
        assertNull(response.getHeaders().getFirst("X-Upstream-Secret"));
        assertNull(response.getHeaders().getFirst(HttpHeaders.LOCATION));
        assertEquals("no-store", response.getHeaders().getCacheControl());
    }

    @Test void acceptsRealAdmissionResponse() {
        serve(201, "application/json", json());
        var result = admit();

        assertEquals(HttpStatus.CREATED, result.getStatusCode());
        assertFalse(result.getBody().toString().contains(TOKEN));
        assertEquals(1,
                result.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).size());
        assertTrue(result.getHeaders().getFirst(HttpHeaders.SET_COOKIE)
                .startsWith("__Host-wj_demo=" + TOKEN + ";"));
        assertNull(result.getHeaders().getFirst("X-Upstream-Secret"));
        assertEquals(1, calls.get());
    }

    @Test void sendsOnlyInternalAdmissionRequest() {
        serve(201, "application/json;charset=UTF-8", json());
        assertEquals(HttpStatus.CREATED, admit().getStatusCode());
        assertEquals("POST|" + PATH + "|false|false|false|0",
                request.get());
    }

    @Test void sanitizesRateLimitResponse() {
        serve(429, "application/json", TOKEN);
        var result = admit();
        rejected(result, HttpStatus.TOO_MANY_REQUESTS,
                "demo_rate_limit_exceeded");
        assertEquals("60",
                result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
        assertEquals(1, calls.get());
    }

    @Test void sanitizesUnavailableResponse() {
        serve(503, "application/json", TOKEN);
        var result = admit();
        rejected(result, HttpStatus.SERVICE_UNAVAILABLE,
                "demo_temporarily_unavailable");
        assertEquals("30",
                result.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
    }

    @Test void rejectsUnexpectedContentType() {
        serve(201, "text/html", json());
        rejected(admit(), HttpStatus.BAD_GATEWAY,
                "invalid_demo_response");
    }

    @Test void rejectsMissingContentType() {
        serve(201, null, json());
        rejected(admit(), HttpStatus.BAD_GATEWAY,
                "invalid_demo_response");
    }

    @Test void rejectsOversizedResponse() {
        serve(201, "application/json", "x".repeat(4097));
        rejected(admit(), HttpStatus.BAD_GATEWAY,
                "invalid_demo_response");
    }

    @Test void rejectsUnexpectedStatus() {
        serve(500, "application/json", TOKEN);
        rejected(admit(), HttpStatus.BAD_GATEWAY,
                "invalid_demo_response");
    }

    @Test void neverFollowsRedirect() {
        var redirects = new AtomicInteger();
        server.createContext("/trap", exchange -> {
            redirects.incrementAndGet();
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });

        serve(307, "application/json", TOKEN);
        rejected(admit(), HttpStatus.BAD_GATEWAY,
                "invalid_demo_response");
        assertEquals(0, redirects.get());
        assertEquals(1, calls.get());
    }

    @Test void constructsDefaultClientWithoutNetworkCall() {
        assertNotNull(new DemoAdmissionHttpClient());
    }
}

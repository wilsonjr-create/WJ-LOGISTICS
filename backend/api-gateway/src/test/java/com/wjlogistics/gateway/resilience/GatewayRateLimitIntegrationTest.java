package com.wjlogistics.gateway.resilience;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "wjlogistics.gateway.rate-limit.auth=2",
                "wjlogistics.gateway.rate-limit.operations=2"
        }
)
class GatewayRateLimitIntegrationTest {

    private static final AtomicInteger AUTH_CALLS =
            new AtomicInteger();

    private static final AtomicInteger OPERATIONS_CALLS =
            new AtomicInteger();

    private static final HttpServer IDENTITY =
            start(AUTH_CALLS);

    private static final HttpServer OPERATIONS =
            start(OPERATIONS_CALLS);

    @LocalServerPort
    private int port;

    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

    @DynamicPropertySource
    static void upstreamProperties(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "wjlogistics.gateway.identity-uri",
                () -> uri(IDENTITY));

        registry.add(
                "wjlogistics.gateway.operations-uri",
                () -> uri(OPERATIONS));
    }

    @AfterAll
    static void stop() {

        IDENTITY.stop(0);
        OPERATIONS.stop(0);
    }

    @Test
    void shouldRejectExcessTrafficWithoutCallingUpstream()
            throws Exception {

        assertEquals(200, post(
                "/api/v1/auth/login").statusCode());

        assertEquals(200, post(
                "/api/v1/auth/refresh").statusCode());

        var rejected = post("/api/v1/auth/login");

        assertRateLimited(rejected);
        assertEquals(2, AUTH_CALLS.get());

        var preflight = send(
                request("/api/v1/auth/login")
                        .header(
                                "Access-Control-Request-Method",
                                "POST")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(200, preflight.statusCode());
        assertEquals(2, AUTH_CALLS.get());

        assertEquals(200, get(
                "/api/v1/vehicles").statusCode());

        assertEquals(200, get(
                "/api/v1/vehicles/count").statusCode());

        assertRateLimited(get(
                "/api/v1/vehicles"));

        assertEquals(2, OPERATIONS_CALLS.get());

        assertEquals(200, get(
                "/api/v1/auth/csrf").statusCode());

        assertEquals(3, AUTH_CALLS.get());

        assertEquals(200, get(
                "/actuator/health").statusCode());

        assertEquals(404, get(
                "/api/v1/vehicles-extra").statusCode());
    }

    private static void assertRateLimited(
            HttpResponse<String> response
    ) {

        assertEquals(429, response.statusCode());

        assertEquals(
                "60",
                response.headers()
                        .firstValue("Retry-After")
                        .orElseThrow());

        assertEquals(
                "no-store",
                response.headers()
                        .firstValue("Cache-Control")
                        .orElseThrow());

        assertEquals(
                "https://localhost:5173",
                response.headers()
                        .firstValue("Access-Control-Allow-Origin")
                        .orElseThrow());

        assertTrue(response.headers()
                .firstValue("X-Correlation-ID")
                .isPresent());

        assertTrue(response.body()
                .contains("RATE_LIMIT_EXCEEDED"));
    }

    private HttpResponse<String> post(String path)
            throws Exception {

        return send(request(path)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build());
    }

    private HttpResponse<String> get(String path)
            throws Exception {

        return send(request(path).GET().build());
    }

    private HttpRequest.Builder request(String path) {

        return HttpRequest.newBuilder()
                .uri(URI.create(
                        "http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .header(
                        "Origin",
                        "https://localhost:5173");
    }

    private HttpResponse<String> send(HttpRequest request)
            throws Exception {

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString());
    }

    private static String uri(HttpServer server) {

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    private static HttpServer start(
            AtomicInteger calls
    ) {

        try {

            var server = HttpServer.create(
                    new InetSocketAddress(
                            "127.0.0.1", 0), 0);

            server.createContext("/", exchange -> {

                try {

                    calls.incrementAndGet();

                    exchange.getRequestBody()
                            .readAllBytes();

                    exchange.sendResponseHeaders(
                            200, -1);

                } finally {

                    exchange.close();
                }
            });

            server.start();

            return server;

        } catch (IOException exception) {

            throw new IllegalStateException(
                    "Test upstream unavailable",
                    exception);
        }
    }
}

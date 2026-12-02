package com.wjlogistics.gateway.resilience;

import com.sun.net.httpserver.HttpServer;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "resilience4j.circuitbreaker.configs.default.wait-duration-in-open-state=30s"
        }
)
class GatewayResilienceIntegrationTest {

    private static final AtomicInteger IDENTITY_STATUS =
            new AtomicInteger(200);

    private static final AtomicInteger OPERATIONS_STATUS =
            new AtomicInteger(200);

    private static final AtomicInteger IDENTITY_CALLS =
            new AtomicInteger();

    private static final AtomicInteger OPERATIONS_CALLS =
            new AtomicInteger();

    private static final HttpServer IDENTITY =
            start(IDENTITY_STATUS, IDENTITY_CALLS);

    private static final HttpServer OPERATIONS =
            start(OPERATIONS_STATUS, OPERATIONS_CALLS);

    @LocalServerPort
    private int port;

    @Autowired
    private CircuitBreakerRegistry registry;

    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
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

    @BeforeEach
    void reset() {

        IDENTITY_STATUS.set(200);
        OPERATIONS_STATUS.set(200);

        IDENTITY_CALLS.set(0);
        OPERATIONS_CALLS.set(0);

        registry.circuitBreaker("identity").reset();
        registry.circuitBreaker("operations").reset();
    }

    @AfterAll
    static void stop() {

        IDENTITY.stop(0);
        OPERATIONS.stop(0);
    }

    @Test
    void shouldForwardHealthyServiceRequest()
            throws Exception {

        var response = get("/api/v1/auth/csrf");

        assertEquals(200, response.statusCode());
        assertEquals(1, IDENTITY_CALLS.get());

        assertEquals(
                CircuitBreaker.State.CLOSED,
                registry.circuitBreaker("identity")
                        .getState());
    }

    @Test
    void shouldReturnSafeFallbackForUpstreamFailure()
            throws Exception {

        IDENTITY_STATUS.set(500);

        var response = get("/api/v1/auth/csrf");

        assertEquals(503, response.statusCode());

        assertTrue(response.body()
                .contains("SERVICE_UNAVAILABLE"));

        assertTrue(response.body()
                .contains("identity"));

        assertFalse(response.body()
                .contains("private-upstream-body"));

        assertEquals(
                "no-store",
                response.headers()
                        .firstValue("Cache-Control")
                        .orElseThrow());

        assertTrue(response.headers()
                .firstValue("X-Correlation-ID")
                .isPresent());

        assertEquals(1, IDENTITY_CALLS.get());
    }

    @Test
    void shouldOpenIdentityCircuitAndPreserveOperations()
            throws Exception {

        IDENTITY_STATUS.set(503);

        for (int i = 0; i < 5; i++) {

            assertEquals(
                    503,
                    get("/api/v1/auth/csrf")
                            .statusCode());
        }

        var identity =
                registry.circuitBreaker("identity");

        assertEquals(
                CircuitBreaker.State.OPEN,
                identity.getState());

        int previousCalls = IDENTITY_CALLS.get();

        assertEquals(
                503,
                get("/api/v1/auth/csrf")
                        .statusCode());

        assertEquals(
                previousCalls,
                IDENTITY_CALLS.get());

        assertEquals(
                200,
                get("/api/v1/vehicles")
                        .statusCode());

        assertEquals(1, OPERATIONS_CALLS.get());

        assertEquals(
                CircuitBreaker.State.CLOSED,
                registry.circuitBreaker("operations")
                        .getState());
    }

    @Test
    void shouldNotCountUnauthorizedResponsesAsFailures()
            throws Exception {

        OPERATIONS_STATUS.set(401);

        for (int i = 0; i < 8; i++) {

            assertEquals(
                    401,
                    get("/api/v1/vehicles")
                            .statusCode());
        }

        assertEquals(8, OPERATIONS_CALLS.get());

        var breaker =
                registry.circuitBreaker("operations");

        assertEquals(
                CircuitBreaker.State.CLOSED,
                breaker.getState());

        assertEquals(
                0,
                breaker.getMetrics()
                        .getNumberOfFailedCalls());
    }

    @Test
    void shouldNotCountForbiddenResponsesAsFailures()
            throws Exception {

        OPERATIONS_STATUS.set(403);

        for (int i = 0; i < 8; i++) {

            assertEquals(
                    403,
                    get("/api/v1/vehicles")
                            .statusCode());
        }

        assertEquals(8, OPERATIONS_CALLS.get());

        assertEquals(
                CircuitBreaker.State.CLOSED,
                registry.circuitBreaker("operations")
                        .getState());
    }

    @Test
    void shouldRecoverThroughHalfOpenState()
            throws Exception {

        var breaker =
                registry.circuitBreaker("operations");

        breaker.transitionToOpenState();

        assertEquals(
                503,
                get("/api/v1/vehicles")
                        .statusCode());

        assertEquals(0, OPERATIONS_CALLS.get());

        breaker.transitionToHalfOpenState();

        assertEquals(
                200,
                get("/api/v1/vehicles")
                        .statusCode());

        assertEquals(
                200,
                get("/api/v1/vehicles")
                        .statusCode());

        assertEquals(2, OPERATIONS_CALLS.get());

        assertEquals(
                CircuitBreaker.State.CLOSED,
                breaker.getState());
    }

    @Test
    void shouldReopenCircuitWhenRecoveryFails()
            throws Exception {

        var breaker =
                registry.circuitBreaker("operations");

        breaker.transitionToOpenState();
        breaker.transitionToHalfOpenState();

        OPERATIONS_STATUS.set(503);

        assertEquals(
                503,
                get("/api/v1/vehicles")
                        .statusCode());

        assertEquals(
                503,
                get("/api/v1/vehicles")
                        .statusCode());

        assertEquals(
                CircuitBreaker.State.OPEN,
                breaker.getState());

        assertEquals(2, OPERATIONS_CALLS.get());
    }

    @Test
    void shouldNotRetryFailedVehicleMutation()
            throws Exception {

        OPERATIONS_STATUS.set(503);

        var request = HttpRequest.newBuilder()
                .uri(gatewayUri("/api/v1/vehicles"))
                .timeout(Duration.ofSeconds(15))
                .header(
                        "Content-Type",
                        "application/json")
                .header(
                        "Authorization",
                        "Bearer test-token")
                .POST(
                        HttpRequest.BodyPublishers.ofString(
                                "{\"licensePlate\":\"RES1A23\"}"))
                .build();

        var response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString());

        assertEquals(503, response.statusCode());
        assertEquals(1, OPERATIONS_CALLS.get());
    }

    @Test
    void shouldNotRetryFailedAuthenticationMutation()
            throws Exception {

        IDENTITY_STATUS.set(503);

        var request = HttpRequest.newBuilder()
                .uri(gatewayUri("/api/v1/auth/refresh"))
                .timeout(Duration.ofSeconds(15))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();

        var response = client.send(
                request,
                HttpResponse.BodyHandlers.ofString());

        assertEquals(503, response.statusCode());
        assertEquals(1, IDENTITY_CALLS.get());
    }

    @Test
    void shouldRejectDirectIdentityFallbackRequest()
            throws Exception {

        assertEquals(
                404,
                get("/internal/fallback/identity")
                        .statusCode());

        assertEquals(0, IDENTITY_CALLS.get());
    }

    @Test
    void shouldRejectDirectOperationsFallbackRequest()
            throws Exception {

        assertEquals(
                404,
                get("/internal/fallback/operations")
                        .statusCode());

        assertEquals(0, OPERATIONS_CALLS.get());
    }

    private HttpResponse<String> get(String path)
            throws Exception {

        var request = HttpRequest.newBuilder()
                .uri(gatewayUri(path))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString());
    }

    private URI gatewayUri(String path) {

        return URI.create(
                "http://127.0.0.1:" + port + path);
    }

    private static String uri(HttpServer server) {

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    private static HttpServer start(
            AtomicInteger status,
            AtomicInteger calls
    ) {

        try {

            var server = HttpServer.create(
                    new InetSocketAddress(
                            "127.0.0.1", 0),
                    0);

            server.createContext("/", exchange -> {

                try {

                    calls.incrementAndGet();

                    exchange.getRequestBody()
                            .readAllBytes();

                    byte[] body =
                            "private-upstream-body"
                                    .getBytes(
                                            StandardCharsets.UTF_8);

                    exchange.getResponseHeaders()
                            .set("Content-Type", "text/plain");

                    exchange.sendResponseHeaders(
                            status.get(), body.length);

                    exchange.getResponseBody()
                            .write(body);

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

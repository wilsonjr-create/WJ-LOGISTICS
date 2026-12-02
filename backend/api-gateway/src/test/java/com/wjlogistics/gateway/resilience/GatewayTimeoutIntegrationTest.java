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
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "resilience4j.timelimiter.configs.default.timeout-duration=2s",
                "resilience4j.circuitbreaker.configs.default.wait-duration-in-open-state=2s"
        }
)
class GatewayTimeoutIntegrationTest {

    private static final AtomicInteger STATUS =
            new AtomicInteger(200);

    private static final AtomicInteger DELAY =
            new AtomicInteger();

    private static final AtomicInteger CALLS =
            new AtomicInteger();

    private static final HttpServer UPSTREAM =
            start();

    @Autowired
    private CircuitBreakerRegistry registry;

    @LocalServerPort
    private int port;

    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

    @DynamicPropertySource
    static void properties(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "wjlogistics.gateway.identity-uri",
                () -> "http://127.0.0.1:"
                        + UPSTREAM.getAddress().getPort());

        registry.add(
                "wjlogistics.gateway.operations-uri",
                () -> "http://127.0.0.1:"
                        + UPSTREAM.getAddress().getPort());
    }

    @BeforeEach
    void reset() {

        STATUS.set(200);
        DELAY.set(0);
        CALLS.set(0);

        registry.circuitBreaker("operations").reset();
    }

    @AfterAll
    static void stop() {

        UPSTREAM.stop(0);
    }

    @Test
    void shouldBoundSlowUpstreamResponse()
            throws Exception {

        DELAY.set(6000);

        long start = System.nanoTime();

        try {

            var response = get();

            long elapsed = Duration.ofNanos(
                    System.nanoTime() - start).toMillis();

            assertEquals(503, response.statusCode());

            assertTrue(response.body()
                    .contains("SERVICE_UNAVAILABLE"));

            assertTrue(
                    elapsed < 5500,
                    "Gateway did not enforce timeout");

            assertEquals(1, CALLS.get());

            assertEquals(
                    1,
                    registry.circuitBreaker("operations")
                            .getMetrics()
                            .getNumberOfFailedCalls());

        } finally {

            DELAY.set(0);

            // Let the intentionally delayed test server
            // finish before another test uses it.
            Thread.sleep(6500);
        }
    }

    @Test
    void shouldRecoverAfterOpenStateWait()
            throws Exception {

        STATUS.set(503);

        var breaker =
                registry.circuitBreaker("operations");

        for (int i = 0; i < 5; i++) {

            assertEquals(
                    503, get().statusCode());
        }

        assertEquals(
                CircuitBreaker.State.OPEN,
                breaker.getState());

        assertEquals(5, CALLS.get());

        STATUS.set(200);

        // The normal request-driven transition must
        // occur without manually changing breaker state.
        Thread.sleep(2200);

        assertEquals(200, get().statusCode());

        assertEquals(
                CircuitBreaker.State.HALF_OPEN,
                breaker.getState());

        assertEquals(200, get().statusCode());

        assertEquals(
                CircuitBreaker.State.CLOSED,
                breaker.getState());

        assertEquals(7, CALLS.get());
    }

    private HttpResponse<String> get()
            throws Exception {

        var request = HttpRequest.newBuilder()
                .uri(URI.create(
                        "http://127.0.0.1:" + port
                                + "/api/v1/vehicles"))
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpServer start() {

        try {

            var server = HttpServer.create(
                    new InetSocketAddress(
                            "127.0.0.1", 0), 0);

            server.createContext("/", exchange -> {

                try {

                    CALLS.incrementAndGet();

                    int delay = DELAY.get();

                    if (delay > 0) {

                        Thread.sleep(delay);
                    }

                    exchange.sendResponseHeaders(
                            STATUS.get(), -1);

                } catch (InterruptedException exception) {

                    Thread.currentThread().interrupt();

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

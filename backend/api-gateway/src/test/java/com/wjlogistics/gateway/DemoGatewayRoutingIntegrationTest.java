package com.wjlogistics.gateway;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import com.wjlogistics.gateway.security.DemoPeerAdmissionFilter;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(DemoGatewayRoutingIntegrationTest.TestRoutes.class)
class DemoGatewayRoutingIntegrationTest {

    private static final String PATH = "/api/demo/v1/session";
    private static final AtomicInteger CALLS = new AtomicInteger();
    private static final HttpServer UPSTREAM = startUpstream();

    @LocalServerPort
    private int port;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestRoutes {
        @Bean
        RouteLocator demoTestRoutes(RouteLocatorBuilder builder) {
            return builder.routes()
                    .route("isolated-demo-admission-test", route -> route
                            .path(PATH)
                            .and().method(HttpMethod.POST)
                            .filters(f -> f.filter(new DemoPeerAdmissionFilter()))
                            .uri("http://127.0.0.1:" + UPSTREAM.getAddress().getPort()))
                    .build();
        }
    }

    private static HttpServer startUpstream() {
        try {
            var server = HttpServer.create(
                    new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                try {
                    CALLS.incrementAndGet();
                    var bytes = "synthetic-only".getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Cache-Control", "no-store");
                    exchange.sendResponseHeaders(201, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } finally {
                    exchange.close();
                }
            });
            server.start();
            return server;
        } catch (Exception e) {
            throw new IllegalStateException("Test upstream startup failed", e);
        }
    }

    @AfterAll
    static void stopUpstream() {
        UPSTREAM.stop(0);
    }

    private HttpResponse<String> send(String method, String path, String fake)
            throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(10))
                    .header("X-Forwarded-For", fake)
                    .header("X-Real-IP", fake)
                    .method(method, HttpRequest.BodyPublishers.noBody())
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    @Test
    void limitsAdmissionAcrossRealHttpConnections() throws Exception {
        int before = CALLS.get();

        for (int i = 0; i < 3; i++) {
            var response = send("POST", PATH, "192.0.2." + (i+1));
            assertEquals(201, response.statusCode());
            assertEquals("synthetic-only", response.body());
        }

        var rejected = send("POST", PATH + "?visitor=other", "198.51.100.1");

        assertEquals(429, rejected.statusCode());
        assertEquals("{\"error\":\"demo_peer_rate_limit_exceeded\"}", rejected.body());
        assertEquals("no-store", rejected.headers().firstValue("Cache-Control").orElseThrow());
        long retry = Long.parseLong(rejected.headers().firstValue("Retry-After").orElseThrow());
        assertTrue(retry >= 1 && retry <= 60);
        assertEquals(before + 3, CALLS.get());
    }

    @Test
    void doesNotRouteOtherMethods() throws Exception {
        int before = CALLS.get();
        assertEquals(404, send("GET", PATH, "192.0.2.1").statusCode());
        assertEquals(404, send("DELETE", PATH, "192.0.2.1").statusCode());
        assertEquals(before, CALLS.get());
    }

    @Test
    void doesNotExposeOtherDemoPaths() throws Exception {
        int before = CALLS.get();
        assertEquals(404, send("POST", PATH + "/other", "192.0.2.1").statusCode());
        assertEquals(404, send("GET", "/internal/demo/ready", "192.0.2.1").statusCode());
        assertEquals(before, CALLS.get());
    }
}
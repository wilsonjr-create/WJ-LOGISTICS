package com.wjlogistics.gateway.config;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.*;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(DemoInternalGatewayRoutingTest.TestRoutes.class)
class DemoInternalGatewayRoutingTest {

    static final String KEY = "a".repeat(64);
    static final String PATH = DemoInternalGatewayRoutes.PATH;
    static final String HEADER = DemoInternalGatewayRoutes.KEY_HEADER;
    static final AtomicInteger CALLS = new AtomicInteger();
    static final HttpServer UPSTREAM = start();

    @LocalServerPort int port;
    @Autowired ApplicationContext context;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestRoutes {
        @Bean
        RouteLocator syntheticInternalRoutes(RouteLocatorBuilder builder) {
            return DemoInternalGatewayRoutes.routes(builder, "127.0.0.1",
                    KEY, "http://127.0.0.1:" + UPSTREAM.getAddress().getPort());
        }
    }

    static HttpServer start() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", e -> {
                try {
                    CALLS.incrementAndGet();
                    boolean safe = e.getRequestHeaders().getFirst(HEADER) == null
                            && e.getRequestURI().getPath().equals("/api/demo/v1/session")
                            && e.getRequestMethod().equals("POST");
                    var body = "synthetic-only".getBytes(StandardCharsets.UTF_8);
                    e.sendResponseHeaders(safe ? 201 : 500, body.length);
                    e.getResponseBody().write(body);
                } finally { e.close(); }
            });
            server.start();
            return server;
        } catch (Exception e) { throw new IllegalStateException(e); }
    }

    @AfterAll static void stop() { UPSTREAM.stop(0); }

    HttpResponse<String> send(String method, String path, String... headers)
            throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            var request = HttpRequest.newBuilder(
                    URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(10))
                    .method(method, HttpRequest.BodyPublishers.noBody());
            if (headers.length > 0) request.headers(headers);
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    @Test void rejectsMissingWrongAndDuplicateKeys() throws Exception {
        int before = CALLS.get();
        assertEquals(403, send("POST", PATH).statusCode());
        assertEquals(403, send("POST", PATH, HEADER, "wrong").statusCode());
        assertEquals(403, send("POST", PATH, HEADER, KEY, HEADER, KEY).statusCode());
        assertEquals(before, CALLS.get());
    }

    @Test void rejectsPrivateCredentialsAndBrowserOrigin() throws Exception {
        int before = CALLS.get();
        assertEquals(403, send("POST", PATH, HEADER, KEY,
                "Authorization", "Bearer synthetic").statusCode());
        assertEquals(403, send("POST", PATH, HEADER, KEY,
                "Cookie", "synthetic=1").statusCode());
        assertEquals(403, send("POST", PATH, HEADER, KEY,
                "Origin", "https://localhost:5173").statusCode());
        assertEquals(before, CALLS.get());
    }

    @Test void forwardsOnlyAuthorizedAdmissionAndAppliesQuota() throws Exception {
        int before = CALLS.get();
        for (int i = 0; i < 3; i++) {
            var r = send("POST", PATH, HEADER, KEY);
            assertEquals(201, r.statusCode());
            assertEquals("synthetic-only", r.body());
        }
        assertEquals(429, send("POST", PATH, HEADER, KEY).statusCode());
        assertEquals(before + 3, CALLS.get());
    }

    @Test void rejectsOtherPathsAndMethods() throws Exception {
        assertEquals(404, send("GET", PATH, HEADER, KEY).statusCode());
        assertEquals(404, send("POST", PATH + "/other", HEADER, KEY).statusCode());
        assertEquals(404, send("GET", "/internal/demo/ready", HEADER, KEY).statusCode());
    }

    @Test void keepsProductionRouteDisabledAndRejectsUnsafeConfiguration() {
        assertFalse(context.containsBean("demoInternalRoutes"));
        assertThrows(IllegalArgumentException.class,
                () -> DemoInternalGatewayRoutes.routes(null, "0.0.0.0", KEY, "http://demo-server:8082"));
        assertThrows(IllegalArgumentException.class,
                () -> DemoInternalGatewayRoutes.routes(null, "127.0.0.1", "", "http://demo-server:8082"));
    }
}
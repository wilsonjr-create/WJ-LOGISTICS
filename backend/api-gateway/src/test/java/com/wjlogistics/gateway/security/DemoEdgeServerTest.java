package com.wjlogistics.gateway.security;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class DemoEdgeServerTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String PATH = DemoBrowserRoutes.PATH;

    private WebTestClient browser(DemoEdgeServer server) {
        return WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + server.port())
                .responseTimeout(Duration.ofSeconds(5))
                .build();
    }

    @Test void bindsExclusivelyToLoopback() {
        try (var server = DemoEdgeServer.start(ORIGIN, 0)) {
            assertTrue(server.isRunning());
            assertTrue(server.port() > 0);
            assertEquals("127.0.0.1",
                    server.address().getAddress().getHostAddress());
        }
    }

    @Test void rejectsInvalidOrigin() {
        assertThrows(IllegalArgumentException.class,
                () -> DemoEdgeServer.start("http://demo.example.com",0));
    }

    @Test void rejectsInvalidPorts() {
        var routes = new DemoBrowserRoutes(ORIGIN);

        assertThrows(IllegalArgumentException.class,
                () -> DemoEdgeServer.start(-1,routes));

        assertThrows(IllegalArgumentException.class,
                () -> DemoEdgeServer.start(65536,routes));
    }

    @Test void rejectsMissingRoutes() {
        assertThrows(NullPointerException.class,
                () -> DemoEdgeServer.start(0,null));
    }

    @Test void servesAnonymousSessionWithoutUpstream() {
        try (var server = DemoEdgeServer.start(ORIGIN,0)) {
            browser(server).get().uri(PATH)
                    .exchange()
                    .expectStatus().isUnauthorized()
                    .expectHeader().valueEquals("Cache-Control","no-store")
                    .expectHeader().doesNotExist("Set-Cookie").expectBody(Void.class);
        }
    }

    @Test void neverExposesPrivateRoutes() {
        try (var server = DemoEdgeServer.start(ORIGIN,0)) {
            var client = browser(server);

            for (String path : new String[]{
                    "/api/v1/auth/login",
                    "/api/v1/auth/refresh",
                    "/api/v1/vehicles",
                    "/internal/demo/admission",
                    "/actuator",
                    "/actuator/health",
                    "/internal/demo/ready"}) {

                client.get().uri(path).exchange()
                        .expectStatus().isNotFound()
                        .expectHeader().valueEquals(
                                "Cache-Control","no-store").expectBody(Void.class);
            }
        }
    }

    @Test void preservesAdmissionQuotaAgainstForwardedHeaders() {
        var calls = new AtomicInteger();

        var routes = new DemoBrowserRoutes(
                ORIGIN,
                () -> {
                    calls.incrementAndGet();
                    return Mono.just(ResponseEntity.status(201)
                            .body(Map.of("workspaceId","synthetic")));
                },
                new DemoBrowserSessionHandler(ORIGIN),
                new DemoPeerRateLimiter());

        try (var server = DemoEdgeServer.start(0,routes)) {
            var client = browser(server);

            for (int i = 0; i < 4; i++) {
                var result = client.post().uri(PATH)
                        .header("Origin",ORIGIN)
                        .header("X-WJ-Demo-Request","1")
                        .header("X-Forwarded-For","203.0.113." + (i + 1))
                        .header("Forwarded","for=203.0.113." + (i + 10))
                        .exchange();

                result.expectStatus().isEqualTo(i < 3 ? 201 : 429).expectBody(Void.class);
            }

            assertEquals(3,calls.get());
        }
    }

    @Test void closesListenerAndSupportsRepeatedClose() {
        var server = DemoEdgeServer.start(ORIGIN,0);
        int port = server.port();

        try {
            server.close();
            assertFalse(server.isRunning());

            assertThrows(IOException.class, () -> {
                try (var socket = new Socket()) {
                    socket.connect(
                            new InetSocketAddress("127.0.0.1",port),1000);
                }
            });

            assertDoesNotThrow(server::close);
        } finally {
            server.close();
        }
    }
}

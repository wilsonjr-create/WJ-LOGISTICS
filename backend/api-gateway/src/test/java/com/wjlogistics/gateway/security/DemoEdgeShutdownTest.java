package com.wjlogistics.gateway.security;

import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class DemoEdgeShutdownTest {

    private static final String ORIGIN = "https://demo.example.com";

    private Socket connect(DemoEdgeServer server) throws Exception {
        var socket = new Socket();
        socket.connect(new InetSocketAddress(
                "127.0.0.1", server.port()), 2000);
        socket.setSoTimeout(4000);
        return socket;
    }

    private void awaitConnections(DemoEdgeServer server, int count)
            throws Exception {

        long deadline = System.nanoTime()
                + Duration.ofSeconds(3).toNanos();

        while (server.activeConnections() != count
                && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }

        assertEquals(count, server.activeConnections());
    }

    private void assertClosed(Socket socket) throws Exception {
        try {
            assertEquals(-1, socket.getInputStream().read());
        } catch (SocketException expected) {
            // A TCP reset also confirms termination.
        }
    }

    @Test void closesAllIdleConnections() throws Exception {
        try (var server = DemoEdgeServer.start(ORIGIN, 0);
             var first = connect(server);
             var second = connect(server)) {

            awaitConnections(server, 2);

            server.close();

            assertFalse(server.isRunning());
            awaitConnections(server, 0);
            assertClosed(first);
            assertClosed(second);
        }
    }

    @Test void cancelsPendingAdmissionDuringShutdown() throws Exception {

        var entered = new CountDownLatch(1);
        var cancelled = new CountDownLatch(1);

        var routes = new DemoBrowserRoutes(
                ORIGIN,
                () -> {
                    entered.countDown();

                    return Mono.<ResponseEntity<?>>never()
                            .doOnCancel(cancelled::countDown);
                },
                new DemoBrowserSessionHandler(ORIGIN),
                new DemoPeerRateLimiter());

        try (var server = DemoEdgeServer.start(0, routes);
             var socket = connect(server)) {

            String request =
                    "POST " + DemoBrowserRoutes.PATH + " HTTP/1.1\r\n"
                    + "Host: 127.0.0.1:" + server.port() + "\r\n"
                    + "Origin: " + ORIGIN + "\r\n"
                    + "X-WJ-Demo-Request: 1\r\n"
                    + "Content-Length: 0\r\n\r\n";

            socket.getOutputStream().write(
                    request.getBytes(StandardCharsets.US_ASCII));
            socket.getOutputStream().flush();

            assertTrue(entered.await(3, TimeUnit.SECONDS));

            server.close();

            assertTrue(cancelled.await(3, TimeUnit.SECONDS));
            assertClosed(socket);
            awaitConnections(server, 0);
        }
    }

    @Test void enforcesMaximumConcurrentConnections() throws Exception {

        var sockets = new ArrayList<Socket>();

        try (var server = DemoEdgeServer.start(ORIGIN, 0)) {
            try {
                for (int i = 0; i < DemoEdgeServer.MAX_CONNECTIONS; i++) {
                    sockets.add(connect(server));
                }

                awaitConnections(server, DemoEdgeServer.MAX_CONNECTIONS);

                try (var excess = connect(server)) {
                    assertClosed(excess);
                }

                server.close();
                awaitConnections(server, 0);

                for (var socket : sockets)
                    assertClosed(socket);

            } finally {
                for (var socket : sockets)
                    socket.close();
            }
        }
    }

    @Test void shutdownDoesNotStopAnotherEdgeServer() throws Exception {

        try (var first = DemoEdgeServer.start(ORIGIN, 0);
             var second = DemoEdgeServer.start(ORIGIN, 0)) {

            first.close();

            assertTrue(second.isRunning());

            WebTestClient.bindToServer()
                    .baseUrl("http://127.0.0.1:" + second.port())
                    .responseTimeout(Duration.ofSeconds(5))
                    .build()
                    .get().uri(DemoBrowserRoutes.PATH)
                    .exchange().expectStatus().isUnauthorized();
        }
    }
}

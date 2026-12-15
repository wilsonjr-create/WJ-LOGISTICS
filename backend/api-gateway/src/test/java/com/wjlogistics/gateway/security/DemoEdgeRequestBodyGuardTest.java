package com.wjlogistics.gateway.security;

import java.net.Socket;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;
import static org.junit.jupiter.api.Assertions.*;

class DemoEdgeRequestBodyGuardTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String PATH = DemoBrowserRoutes.PATH;
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);

    private final AtomicInteger admissions = new AtomicInteger();
    private final AtomicInteger lifecycle = new AtomicInteger();

    private DemoEdgeServer server;
    private WebTestClient browser;

    @BeforeEach void start() {
        var sessions = new DemoBrowserSessionHandler(
                ORIGIN,
                token -> {
                    lifecycle.incrementAndGet();
                    return Mono.just(ResponseEntity.status(401).build());
                },
                token -> {
                    lifecycle.incrementAndGet();
                    return Mono.just(ResponseEntity.noContent().build());
                });

        var routes = new DemoBrowserRoutes(
                ORIGIN,
                () -> {
                    admissions.incrementAndGet();
                    return Mono.just(ResponseEntity.status(201)
                            .body(Map.of("workspaceId","synthetic")));
                },
                sessions,
                new DemoPeerRateLimiter());

        server = DemoEdgeServer.start(0,routes);

        browser = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + server.port())
                .responseTimeout(Duration.ofSeconds(5))
                .build();
    }

    @AfterEach void stop() {
        if (server != null) server.close();
    }

    private String raw(String method, String headers,
                       boolean credential) throws Exception {

        try (var socket = new Socket()) {

            socket.connect(new InetSocketAddress(
                    "127.0.0.1",server.port()),2000);

            socket.setSoTimeout(4000);

            String request = method + " " + PATH + " HTTP/1.1\r\n"
                    + "Host: 127.0.0.1:" + server.port() + "\r\n"
                    + "Origin: " + ORIGIN + "\r\n"
                    + "X-WJ-Demo-Request: 1\r\n"
                    + (credential ? "Cookie: __Host-wj_demo="
                            + TOKEN + "\r\n" : "")
                    + headers + "\r\n";

            socket.getOutputStream().write(
                    request.getBytes(StandardCharsets.US_ASCII));

            socket.getOutputStream().flush();

            return new String(socket.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
        }
    }

    private void rejected(String response, int status) {
        assertTrue(response.startsWith("HTTP/1.1 " + status + " "));

        String normalized = response.toLowerCase(Locale.ROOT);

        assertTrue(normalized.contains("connection: close"));
        assertTrue(normalized.contains("cache-control: no-store"));
        assertFalse(normalized.contains("set-cookie:"));
        assertFalse(response.contains(TOKEN));

        assertEquals(0,admissions.get());
        assertEquals(0,lifecycle.get());
    }

    @Test void rejectsPostBodyBeforeReceivingBytes() throws Exception {
        rejected(raw("POST","Content-Length: 10\r\n",false),413);
    }

    @Test void rejectsGetBodyBeforeUpstream() throws Exception {
        rejected(raw("GET","Content-Length: 1\r\n",true),413);
    }

    @Test void rejectsDeleteBodyBeforeUpstream() throws Exception {
        rejected(raw("DELETE","Content-Length: 1\r\n",true),413);
    }

    @Test void rejectsChunkedFramingBeforeReceivingChunks() throws Exception {
        rejected(raw("POST","Transfer-Encoding: chunked\r\n",false),413);
    }

    @Test void rejectsExpectContinueWithoutInterimResponse() throws Exception {
        String response = raw("POST",
                "Content-Length: 10\r\nExpect: 100-continue\r\n",false);

        rejected(response,417);
        assertFalse(response.contains("100 Continue"));
    }

    @Test void rejectsOversizedDeclaredBody() throws Exception {
        rejected(raw("POST","Content-Length: 1000000000\r\n",false),413);
    }

    @Test void preservesQuotaAfterRejectedBodies() throws Exception {

        for (int i = 0; i < 4; i++)
            rejected(raw("POST","Content-Length: 1\r\n",false),413);

        for (int i = 0; i < 3; i++) {
            browser.post().uri(PATH)
                    .header("Origin",ORIGIN)
                    .header("X-WJ-Demo-Request","1")
                    .header("Content-Length","0")
                    .exchange().expectStatus().isCreated().expectBody(Void.class);
        }

        assertEquals(3,admissions.get());
    }

    @Test void allowsBodylessSessionLifecycle() {

        browser.get().uri(PATH)
                .header(HttpHeaders.COOKIE,"__Host-wj_demo=" + TOKEN)
                .exchange().expectStatus().isUnauthorized().expectBody(Void.class);

        browser.delete().uri(PATH)
                .header("Origin",ORIGIN)
                .header("X-WJ-Demo-Request","1")
                .header(HttpHeaders.COOKIE,"__Host-wj_demo=" + TOKEN)
                .exchange().expectStatus().isNoContent().expectBody().isEmpty();

        assertEquals(2,lifecycle.get());
        assertEquals(0,admissions.get());
    }
}

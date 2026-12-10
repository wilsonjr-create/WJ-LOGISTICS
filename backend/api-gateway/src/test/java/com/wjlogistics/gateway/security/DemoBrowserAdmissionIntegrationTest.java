package com.wjlogistics.gateway.security;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoBrowserAdmissionIntegrationTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String PATH = "/api/demo/v1/session";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String PAIR = "__Host-wj_demo=" + TOKEN;
    private static final String ID =
            "12345678-1234-1234-1234-123456789abc";

    private final AtomicInteger calls = new AtomicInteger();
    private HttpServer upstream;
    private WebTestClient browser;

    @BeforeEach void start() throws Exception {
        upstream = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0);
        upstream.start();

        var client = new DemoAdmissionHttpClient(URI.create(
                "http://127.0.0.1:" + upstream.getAddress().getPort() + PATH));

        var handler = new DemoBrowserAdmissionHandler(ORIGIN, client::admit);

        var route = RouterFunctions.route(RequestPredicates.path(PATH),
                request -> handler.handle(request.method(),
                        request.headers().asHttpHeaders())
                        .flatMap(result -> ServerResponse
                                .status(result.getStatusCode())
                                .headers(h -> h.addAll(result.getHeaders()))
                                .bodyValue(result.getBody())));

        browser = WebTestClient.bindToRouterFunction(route).build();
    }

    @AfterEach void stop() {
        upstream.stop(0);
    }

    private void serve(int status, String body) {
        upstream.createContext(PATH, exchange -> {
            try {
                calls.incrementAndGet();
                var headers = exchange.getResponseHeaders();
                headers.set("Content-Type", "application/json");
                headers.set("Set-Cookie", "untrusted=" + TOKEN);
                headers.set("X-Upstream-Secret", TOKEN);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } finally {
                exchange.close();
            }
        });
    }

    private String validJson() {
        Instant now = Instant.now().minusSeconds(1);
        return """
                {"workspaceId":"%s","createdAt":"%s",
                "expiresAt":"%s","credential":"%s","tokenType":"Bearer"}
                """.formatted(ID, now, now.plusSeconds(1800), TOKEN);
    }

    private WebTestClient.RequestBodySpec post() {
        return browser.post().uri(PATH)
                .header("Origin", ORIGIN)
                .header("X-WJ-Demo-Request", "1");
    }

    @Test void issuesSecureCookieAndPublicMetadata() {
        serve(201, validJson());

        String body = post().exchange()
                .expectStatus().isCreated()
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectHeader().doesNotExist("X-Upstream-Secret")
                .expectHeader().value("Set-Cookie", cookie -> {
                    assertTrue(cookie.startsWith(PAIR + ";"));
                    assertTrue(cookie.contains("HttpOnly"));
                    assertTrue(cookie.contains("Secure"));
                    assertTrue(cookie.contains("SameSite=Strict"));
                    assertFalse(cookie.contains("Domain="));
                })
                .expectBody(String.class).returnResult().getResponseBody();

        assertNotNull(body);
        assertTrue(body.contains(ID));
        assertFalse(body.contains(TOKEN));
        assertFalse(body.contains("credential"));
        assertFalse(body.contains("tokenType"));
        assertEquals(1, calls.get());
    }

    @Test void blocksCrossOriginBeforeUpstream() {
        browser.post().uri(PATH)
                .header("Origin", "https://other.example.com")
                .header("X-WJ-Demo-Request", "1")
                .exchange().expectStatus().isForbidden();
        assertEquals(0, calls.get());
    }

    @Test void blocksMissingCsrfMarker() {
        browser.post().uri(PATH).header("Origin", ORIGIN)
                .exchange().expectStatus().isForbidden();
        assertEquals(0, calls.get());
    }

    @Test void blocksExistingSession() {
        post().header(HttpHeaders.COOKIE, PAIR)
                .exchange().expectStatus().isEqualTo(409);
        assertEquals(0, calls.get());
    }

    @Test void blocksDuplicateCookies() {
        post().header(HttpHeaders.COOKIE, PAIR + "; " + PAIR)
                .exchange().expectStatus().isBadRequest();
        assertEquals(0, calls.get());
    }

    @Test void sanitizesRateLimit() {
        serve(429, TOKEN);
        String body = post().exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().valueEquals("Retry-After", "60")
                .expectHeader().doesNotExist("Set-Cookie")
                .expectHeader().doesNotExist("X-Upstream-Secret")
                .expectBody(String.class).returnResult().getResponseBody();
        assertNotNull(body);
        assertFalse(body.contains(TOKEN));
        assertEquals(1, calls.get());
    }

    @Test void rejectsMalformedUpstreamResponse() {
        serve(201, TOKEN);
        post().exchange().expectStatus().isEqualTo(502)
                .expectHeader().doesNotExist("Set-Cookie");
        assertEquals(1, calls.get());
    }

    @Test void rejectsWrongMethod() {
        browser.get().uri(PATH).exchange()
                .expectStatus().isEqualTo(405)
                .expectHeader().valueEquals("Allow", "POST");
        assertEquals(0, calls.get());
    }
}

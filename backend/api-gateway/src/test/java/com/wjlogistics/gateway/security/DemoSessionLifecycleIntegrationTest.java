package com.wjlogistics.gateway.security;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.*;
import static org.junit.jupiter.api.Assertions.*;

class DemoSessionLifecycleIntegrationTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String PATH = "/api/demo/v1/session";
    private static final String WORKSPACE = "/api/demo/v1/workspace";
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String PAIR = "__Host-wj_demo=" + TOKEN;
    private static final String ID =
            "12345678-1234-1234-1234-123456789abc";

    private final AtomicBoolean active = new AtomicBoolean();
    private final AtomicBoolean unavailable = new AtomicBoolean();
    private final AtomicInteger admissions = new AtomicInteger();
    private final AtomicInteger queries = new AtomicInteger();
    private final AtomicInteger revocations = new AtomicInteger();

    private HttpServer upstream;
    private WebTestClient browser;
    private WebTestClient workspaceBrowser;
    private Instant created;

    @BeforeEach void start() throws Exception {
        created = Instant.now().minusSeconds(1);

        upstream = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0), 0);

        upstream.createContext(PATH, e -> {
            int status;
            String body;

            try {
                String method = e.getRequestMethod();

                if (unavailable.get()) {
                    status = 503;
                    body = "{\"error\":\"unavailable\"}";
                } else if ("POST".equals(method)) {
                    admissions.incrementAndGet();
                    active.set(true);
                    status = 201;
                    body = metadata().replace("}",
                            ",\"credential\":\"" + TOKEN
                            + "\",\"tokenType\":\"Bearer\"}");
                } else {
                    boolean authorized = active.get()
                            && ("Bearer " + TOKEN).equals(
                            e.getRequestHeaders().getFirst("Authorization"));

                    if ("GET".equals(method))
                        queries.incrementAndGet();

                    if ("DELETE".equals(method))
                        revocations.incrementAndGet();

                    if (!authorized) {
                        status = 401;
                        body = "{\"error\":\"invalid_demo_session\"}";
                    } else if ("GET".equals(method)) {
                        status = 200;
                        body = metadata();
                    } else if ("DELETE".equals(method)) {
                        active.set(false);
                        status = 204;
                        body = "";
                    } else {
                        status = 405;
                        body = "{}";
                    }
                }

                e.getResponseHeaders().set("Content-Type","application/json");
                e.getResponseHeaders().set("X-Upstream-Secret",TOKEN);
                e.getResponseHeaders().set("Set-Cookie","untrusted=" + TOKEN);

                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                e.sendResponseHeaders(status,status == 204 ? -1 : bytes.length);

                if (status != 204)
                    e.getResponseBody().write(bytes);

            } finally { e.close(); }
        });

        upstream.start();

        URI destination = URI.create("http://127.0.0.1:"
                + upstream.getAddress().getPort() + PATH);

        var admissionClient = new DemoAdmissionHttpClient(destination);
        var sessionClient = new DemoSessionHttpClient(destination);

        var admission = new DemoBrowserAdmissionHandler(
                ORIGIN, admissionClient::admit);

        var lifecycle = new DemoBrowserSessionHandler(
                ORIGIN, sessionClient::current, sessionClient::revoke);

        var route = RouterFunctions.route(RequestPredicates.path(PATH),
                request -> {
                    var result = HttpMethod.POST.equals(request.method())
                            ? admission.handle(request.method(),
                                    request.headers().asHttpHeaders())
                            : lifecycle.handle(request.method(),
                                    request.headers().asHttpHeaders());

                    return result.flatMap(r -> {
                        var builder = ServerResponse.status(r.getStatusCode())
                                .headers(h -> h.addAll(r.getHeaders()));

                        return r.getBody() == null
                                ? builder.build()
                                : builder.bodyValue(r.getBody());
                    });
                });

        browser = WebTestClient.bindToRouterFunction(route).build();
        workspaceBrowser = WebTestClient.bindToRouterFunction(new DemoBrowserRoutes(
                ORIGIN, admissionClient::admit, lifecycle, new DemoPeerRateLimiter()).router()).build();
    }

    @AfterEach void stop() {
        upstream.stop(0);
    }

    private String metadata() {
        return "{\"workspaceId\":\"" + ID
                + "\",\"createdAt\":\"" + created
                + "\",\"expiresAt\":\"" + created.plusSeconds(1800) + "\"}";
    }

    private WebTestClient.RequestBodySpec request(HttpMethod method) {
        return browser.method(method).uri(PATH)
                .header("Origin",ORIGIN)
                .header("X-WJ-Demo-Request","1");
    }

    private void issue() {
        String body = request(HttpMethod.POST).exchange()
                .expectStatus().isCreated()
                .expectHeader().value("Set-Cookie",
                        value -> assertTrue(value.startsWith(PAIR + ";")))
                .expectHeader().doesNotExist("X-Upstream-Secret")
                .expectHeader().valueEquals("Cache-Control","no-store")
                .expectBody(String.class).returnResult().getResponseBody();

        assertNotNull(body);
        assertTrue(body.contains(ID));
        assertFalse(body.contains(TOKEN));
        assertTrue(active.get());
    }

    private WebTestClient.ResponseSpec session(HttpMethod method) {
        return request(method).header(HttpHeaders.COOKIE,PAIR).exchange();
    }

    private void assertCleared(WebTestClient.ResponseSpec result) {
        result.expectHeader().value("Set-Cookie",cookie -> {
            assertTrue(cookie.startsWith("__Host-wj_demo=;"));
            assertTrue(cookie.contains("Max-Age=0"));
            assertTrue(cookie.contains("Secure"));
            assertTrue(cookie.contains("HttpOnly"));
            assertTrue(cookie.contains("SameSite=Strict"));
            assertFalse(cookie.contains(TOKEN));
        });
    }

    @Test void workspaceUsesOnlyTheActiveSessionAndHasNoMutationRoutes() {
        workspaceBrowser.get().uri(WORKSPACE).exchange().expectStatus().isUnauthorized();
        workspaceBrowser.post().uri(WORKSPACE).exchange().expectStatus().isEqualTo(405);
        workspaceBrowser.get().uri(WORKSPACE + "?workspaceId=other").exchange().expectStatus().isNotFound();

        issue();
        workspaceBrowser.get().uri(WORKSPACE).header(HttpHeaders.COOKIE, PAIR)
                .header(HttpHeaders.ORIGIN, "https://other.example.com")
                .exchange().expectStatus().isForbidden();
        workspaceBrowser.get().uri(WORKSPACE).header(HttpHeaders.COOKIE, PAIR)
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectHeader().doesNotExist("X-Upstream-Secret")
                .expectBody().jsonPath("$.workspaceId").isEqualTo(ID)
                .jsonPath("$.deliveries.length()").isEqualTo(4)
                .jsonPath("$.deliveries[0].reference").isEqualTo("WJ-12345678-01");

        session(HttpMethod.DELETE).expectStatus().isNoContent();
        assertCleared(workspaceBrowser.get().uri(WORKSPACE).header(HttpHeaders.COOKIE, PAIR)
                .exchange().expectStatus().isUnauthorized());
        String deliveryId = DemoWorkspaceOverview.forWorkspace(ID).deliveries().getFirst().id();
        assertCleared(workspaceBrowser.get().uri(WORKSPACE + "/deliveries/" + deliveryId)
                .header(HttpHeaders.COOKIE, PAIR).exchange().expectStatus().isUnauthorized());
    }

    @Test void completesFullLifecycleAndRejectsReplay() {
        issue();

        String body = session(HttpMethod.GET)
                .expectStatus().isOk()
                .expectHeader().doesNotExist("Set-Cookie")
                .expectHeader().doesNotExist("X-Upstream-Secret")
                .expectBody(String.class).returnResult().getResponseBody();

        assertNotNull(body);
        assertTrue(body.contains(ID));
        assertFalse(body.contains(TOKEN));

        var logout = session(HttpMethod.DELETE)
                .expectStatus().isNoContent();

        assertCleared(logout);
        logout.expectBody().isEmpty();

        assertCleared(session(HttpMethod.GET)
                .expectStatus().isUnauthorized());

        assertFalse(active.get());
        assertEquals(1,admissions.get());
        assertEquals(2,queries.get());
        assertEquals(1,revocations.get());
    }

    @Test void deniesRepeatedAdmissionWithCookie() {
        issue();
        session(HttpMethod.POST).expectStatus().isEqualTo(409);
        assertEquals(1,admissions.get());
    }

    @Test void blocksCrossOriginRevocation() {
        issue();

        browser.delete().uri(PATH)
                .header("Origin","https://other.example.com")
                .header("X-WJ-Demo-Request","1")
                .header(HttpHeaders.COOKIE,PAIR)
                .exchange().expectStatus().isForbidden();

        assertTrue(active.get());
        assertEquals(0,revocations.get());
    }

    @Test void preservesSessionDuringOutage() {
        issue();
        unavailable.set(true);

        session(HttpMethod.DELETE).expectStatus().isEqualTo(503)
                .expectHeader().doesNotExist("Set-Cookie");

        assertTrue(active.get());

        unavailable.set(false);

        assertCleared(session(HttpMethod.DELETE)
                .expectStatus().isNoContent());

        assertFalse(active.get());
    }

    @Test void supportsIdempotentRevocation() {
        issue();

        assertCleared(session(HttpMethod.DELETE)
                .expectStatus().isNoContent());

        assertCleared(session(HttpMethod.DELETE)
                .expectStatus().isNoContent());

        assertFalse(active.get());
        assertEquals(2,revocations.get());
    }

    @Test void rejectsMissingCredentialsWithoutUpstream() {
        request(HttpMethod.GET).exchange()
                .expectStatus().isUnauthorized();

        assertCleared(request(HttpMethod.DELETE).exchange()
                .expectStatus().isNoContent());

        assertEquals(0,queries.get());
        assertEquals(0,revocations.get());
    }

    @Test void clearsInvalidSessionDuringQuery() {
        issue();
        active.set(false);

        assertCleared(session(HttpMethod.GET)
                .expectStatus().isUnauthorized());

        assertEquals(1,queries.get());
    }

    @Test void blocksAmbiguousCredentialsBeforeUpstream() {
        issue();

        request(HttpMethod.DELETE)
                .header(HttpHeaders.COOKIE,PAIR + "; " + PAIR)
                .exchange().expectStatus().isBadRequest()
                .expectHeader().doesNotExist("Set-Cookie");

        assertTrue(active.get());
        assertEquals(0,revocations.get());
    }
}

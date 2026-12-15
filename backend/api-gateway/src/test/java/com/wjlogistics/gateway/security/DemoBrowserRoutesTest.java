package com.wjlogistics.gateway.security;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.server.reactive.ReactorHttpHandlerAdapter;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.server.RouterFunctions;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import static org.junit.jupiter.api.Assertions.*;

class DemoBrowserRoutesTest {

    private static final String ORIGIN = "https://demo.example.com";
    private static final String PATH = DemoBrowserRoutes.PATH;
    private static final String TOKEN = "wj_demo_" + "A".repeat(43);

    private final AtomicInteger admissions = new AtomicInteger();
    private final AtomicLong ticker = new AtomicLong();
    private DisposableServer server;
    private WebTestClient browser;

    @BeforeEach void start() {

        var lifecycle = new DemoBrowserSessionHandler(
                ORIGIN,
                token -> Mono.just(ResponseEntity.status(401).build()),
                token -> Mono.just(ResponseEntity.noContent().build()));

        var routes = new DemoBrowserRoutes(
                ORIGIN,
                () -> {
                    admissions.incrementAndGet();
                    return Mono.just(ResponseEntity.status(201)
                            .cacheControl(CacheControl.noStore())
                            .body(Map.of("workspaceId", "synthetic")));
                },
                lifecycle,
                new DemoPeerRateLimiter(ticker::get, 1024));

        var handler = RouterFunctions.toHttpHandler(routes.router());

        server = HttpServer.create()
                .host("127.0.0.1")
                .port(0)
                .handle(new ReactorHttpHandlerAdapter(handler))
                .bindNow(Duration.ofSeconds(10));

        browser = WebTestClient.bindToServer()
                .baseUrl("http://127.0.0.1:" + server.port())
                .responseTimeout(Duration.ofSeconds(5))
                .build();
    }

    @AfterEach void stop() {
        if (server != null) server.disposeNow();
    }

    private WebTestClient.RequestBodySpec post() {
        return browser.post().uri(PATH)
                .header("Origin", ORIGIN)
                .header("X-WJ-Demo-Request", "1");
    }

    private void exhaustQuota() {
        for (int i = 0; i < 3; i++)
            post().exchange().expectStatus().isCreated().expectBody(Void.class);
    }

    @Test void enforcesAdmissionQuota() {
        exhaustQuota();

        post().exchange().expectStatus().isEqualTo(429)
                .expectHeader().valueEquals("Retry-After", "60")
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectHeader().doesNotExist("Set-Cookie").expectBody(Void.class);

        assertEquals(3, admissions.get());
    }

    @Test void restoresQuotaAfterWindow() {
        exhaustQuota();
        post().exchange().expectStatus().isEqualTo(429).expectBody(Void.class);

        ticker.addAndGet(Duration.ofMinutes(1).toNanos());

        post().exchange().expectStatus().isCreated().expectBody(Void.class);
        assertEquals(4, admissions.get());
    }

    @Test void ignoresForwardedIdentity() {
        exhaustQuota();

        post().header("X-Forwarded-For", "203.0.113.20")
                .header("X-Real-IP", "203.0.113.30")
                .header("Forwarded", "for=203.0.113.40")
                .exchange().expectStatus().isEqualTo(429).expectBody(Void.class);

        assertEquals(3, admissions.get());
    }

    @Test void rejectsInvalidOriginWithoutConsumingQuota() {
        for (int i = 0; i < 4; i++) {
            browser.post().uri(PATH)
                    .header("Origin", "https://other.example.com")
                    .header("X-WJ-Demo-Request", "1")
                    .exchange().expectStatus().isForbidden().expectBody(Void.class);
        }

        exhaustQuota();
        assertEquals(3, admissions.get());
    }

    @Test void existingSessionDoesNotConsumeAdmissionQuota() {
        for (int i = 0; i < 4; i++) {
            post().header(HttpHeaders.COOKIE,
                    "__Host-wj_demo=" + TOKEN)
                    .exchange().expectStatus().isEqualTo(409).expectBody(Void.class);
        }

        exhaustQuota();
        assertEquals(3, admissions.get());
    }

    @Test void keepsLifecycleAvailableAfterAdmissionLimit() {
        exhaustQuota();

        browser.get().uri(PATH)
                .exchange().expectStatus().isUnauthorized().expectBody(Void.class);

        browser.delete().uri(PATH)
                .header("Origin", ORIGIN)
                .header("X-WJ-Demo-Request", "1")
                .exchange().expectStatus().isNoContent()
                .expectHeader().exists("Set-Cookie").expectBody().isEmpty();

        assertEquals(3, admissions.get());
    }

    @Test void rejectsPrivateAndUnknownRoutes() {
        for (String path : new String[]{
                "/api/v1/auth/login",
                "/actuator",
                "/internal/demo/admission",
                PATH + "/",
                PATH + "?credential=synthetic"}) {

            browser.get().uri(path).exchange()
                    .expectStatus().isNotFound()
                    .expectHeader().valueEquals(
                            "Cache-Control", "no-store").expectBody(Void.class);
        }

        assertEquals(0, admissions.get());
    }

    @Test void rejectsUnsupportedMethods() {
        browser.put().uri(PATH).exchange()
                .expectStatus().isEqualTo(405).expectBody(Void.class);

        browser.options().uri(PATH).exchange()
                .expectStatus().isEqualTo(405).expectBody(Void.class);

        assertEquals(0, admissions.get());
        assertNotNull(new DemoBrowserRoutes(ORIGIN).router());
    }
}

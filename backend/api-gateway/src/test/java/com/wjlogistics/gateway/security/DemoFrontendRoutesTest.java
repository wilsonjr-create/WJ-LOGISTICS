package com.wjlogistics.gateway.security;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.junit.jupiter.api.Assertions.assertThrows;

class DemoFrontendRoutesTest {

    @TempDir
    Path frontend;

    @Test
    void servesTheBuiltDemoAndKeepsThePrivateRoutesUnavailable() throws Exception {
        Files.writeString(frontend.resolve("index.html"), "<h1>Live Demo</h1>");
        Files.writeString(Files.createDirectory(frontend.resolve("assets")).resolve("demo.js"),
                "console.log('demo');");
        Files.writeString(Files.createDirectory(frontend.resolve("brand")).resolve("mark.svg"),
                "<svg xmlns='http://www.w3.org/2000/svg'/>");
        Files.writeString(frontend.resolve("favicon.svg"), "<svg xmlns='http://www.w3.org/2000/svg'/>");

        var routes = DemoFrontendRoutes.router(frontend)
                .and(new DemoBrowserRoutes("https://localhost").router());
        var client = WebTestClient.bindToRouterFunction(routes).build();

        client.get().uri("/demo/").exchange().expectStatus().isOk()
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectBody(String.class).isEqualTo("<h1>Live Demo</h1>");
        client.head().uri("/technology").exchange().expectStatus().isOk().expectBody().isEmpty();
        client.get().uri("/assets/demo.js").exchange().expectStatus().isOk()
                .expectBody(String.class).isEqualTo("console.log('demo');");
        client.get().uri("/brand/mark.svg").exchange().expectStatus().isOk();
        client.get().uri("/favicon.svg").exchange().expectStatus().isOk();
        client.get().uri("/assets/missing.js").exchange().expectStatus().isNotFound();
        client.post().uri("/demo").exchange().expectStatus().isNotFound();
        client.get().uri("/login").exchange().expectStatus().isNotFound();
        client.get().uri("/api/v1/vehicles").exchange().expectStatus().isNotFound();
        client.get().uri("/api/demo/v1/session").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void rejectsAnIncompleteFrontendBuild() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> DemoFrontendRoutes.router(frontend));
        Files.writeString(frontend.resolve("index.html"), "<h1>Live Demo</h1>");
        assertThrows(IllegalArgumentException.class, () -> DemoFrontendRoutes.router(frontend));
    }
}

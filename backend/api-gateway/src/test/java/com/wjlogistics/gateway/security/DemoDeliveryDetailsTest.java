package com.wjlogistics.gateway.security;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class DemoDeliveryDetailsTest {

    private static final String DETAILS = "/api/demo/v1/workspace/deliveries/";
    private static final String FIRST = "12345678-0000-4000-8000-000000000001";
    private static final String SECOND = "12345678-0000-4000-8000-000000000002";
    private static final String FIRST_TOKEN = "wj_demo_" + "A".repeat(43);
    private static final String SECOND_TOKEN = "wj_demo_" + "B".repeat(43);

    @Test
    void servesOnlyDeliveriesFromTheAuthorizedWorkspace() {
        var sessions = Map.of(FIRST_TOKEN, FIRST, SECOND_TOKEN, SECOND);
        var sessionHandler = new DemoBrowserSessionHandler("https://demo.example.com", credential -> {
            var workspace = sessions.get(credential);
            return Mono.just(workspace == null ? ResponseEntity.status(401).build()
                    : ResponseEntity.ok(new DemoAdmissionResponseFactory.SessionMetadata(workspace, "", "")));
        }, credential -> Mono.just(ResponseEntity.noContent().build()));
        var browser = WebTestClient.bindToRouterFunction(new DemoBrowserRoutes(
                "https://demo.example.com", Mono::empty, sessionHandler, new DemoPeerRateLimiter()).router()).build();
        var first = DemoWorkspaceOverview.forWorkspace(FIRST).deliveries().getFirst();
        var second = DemoWorkspaceOverview.forWorkspace(SECOND).deliveries().getFirst();
        assertEquals(first.reference(), second.reference());
        assertNotEquals(first.id(), second.id());

        browser.get().uri(DETAILS + first.id()).header(HttpHeaders.COOKIE, "__Host-wj_demo=" + FIRST_TOKEN)
                .exchange().expectStatus().isOk().expectHeader().valueEquals("Cache-Control", "no-store")
                .expectBody().jsonPath("$.workspaceId").isEqualTo(FIRST)
                .jsonPath("$.delivery.id").isEqualTo(first.id())
                .jsonPath("$.delivery.status").isEqualTo(first.status().name())
                .jsonPath("$.stops[0]").isEqualTo(first.origin())
                .jsonPath("$.stops[2]").isEqualTo(first.destination())
                .jsonPath("$.path.length()").isEqualTo(3)
                .jsonPath("$.path[0].longitude").isNumber()
                .jsonPath("$.path[0].latitude").isNumber()
                .jsonPath("$.progress").isEqualTo(0.36);
        browser.get().uri(DETAILS + second.id()).header(HttpHeaders.COOKIE, "__Host-wj_demo=" + SECOND_TOKEN)
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.workspaceId").isEqualTo(SECOND);

        for (String id : new String[]{second.id(), "00000000-0000-4000-8000-000000000000"}) {
            browser.get().uri(DETAILS + id).header(HttpHeaders.COOKIE, "__Host-wj_demo=" + FIRST_TOKEN)
                    .exchange().expectStatus().isNotFound().expectBody()
                    .json("{\"error\":\"demo_delivery_not_found\"}");
        }
        browser.get().uri(DETAILS + first.id()).header(HttpHeaders.COOKIE, "__Host-wj_demo=" + SECOND_TOKEN)
                .exchange().expectStatus().isNotFound();
        browser.get().uri(DETAILS + first.id()).exchange().expectStatus().isUnauthorized();
        browser.get().uri(DETAILS + first.id() + "?workspaceId=" + SECOND)
                .header(HttpHeaders.COOKIE, "__Host-wj_demo=" + FIRST_TOKEN)
                .exchange().expectStatus().isNotFound();
    }

    @Test
    void placesPlannedAndDeliveredVehiclesAtOppositeEndsOfTheRoute() {
        var workspace = DemoWorkspaceOverview.forWorkspace(FIRST);
        var deliveries = workspace.deliveries();
        assertEquals(0.68, workspace.delivery(deliveries.get(1).id()).orElseThrow().progress());
        assertEquals(0, workspace.delivery(deliveries.get(2).id()).orElseThrow().progress());
        assertEquals(1, workspace.delivery(deliveries.get(3).id()).orElseThrow().progress());
    }
}

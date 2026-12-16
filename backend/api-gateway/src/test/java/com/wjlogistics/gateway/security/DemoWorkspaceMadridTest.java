package com.wjlogistics.gateway.security;

import java.util.HashSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DemoWorkspaceMadridTest {

    @Test
    void everyWorkspaceDeliveryStartsAtMadrid() {
        for (int i = 1; i <= 32; i++) {
            var workspace = DemoWorkspaceOverview.forWorkspace(new UUID(0, i).toString());
            assertEquals(4, workspace.deliveries().size());
            var destinations = new HashSet<String>();

            for (var delivery : workspace.deliveries()) {
                var detail = workspace.delivery(delivery.id()).orElseThrow();
                assertEquals("Madrid", delivery.origin());
                assertEquals("Madrid", detail.stops().getFirst());
                assertEquals(delivery.destination(), detail.stops().getLast());
                assertEquals(-3.70256, detail.path().getFirst().longitude(), 0.00001);
                assertEquals(40.41650, detail.path().getFirst().latitude(), 0.00001);
                assertTrue(destinations.add(delivery.destination()));
            }
        }
    }
}

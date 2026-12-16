package com.wjlogistics.health;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerHealthProbeTest {

    @Test
    void acceptsHealthyResponse() throws IOException {
        assertTrue(probe(200, "{\"status\":\"UP\"}"));
    }

    @Test
    void acceptsHealthGroups() throws IOException {
        assertTrue(probe(
            200,
            "{\"status\":\"UP\",\"groups\":[\"liveness\",\"readiness\"]}"
        ));
    }

    @Test
    void acceptsGroupsBeforeStatus() throws IOException {
        assertTrue(probe(
            200,
            "{\"groups\":[\"liveness\",\"readiness\"],\"status\":\"UP\"}"
        ));
    }

    @Test
    void rejectsGroupsBeforeDownStatus() throws IOException {
        assertFalse(probe(
            200,
            "{\"groups\":[\"liveness\",\"readiness\"],\"status\":\"DOWN\"}"
        ));
    }

    @Test
    void rejectsDuplicateStatus() throws IOException {
        assertFalse(probe(
            200,
            "{\"status\":\"UP\",\"status\":\"DOWN\"}"
        ));
    }

    @Test
    void rejectsDownStatus() throws IOException {
        assertFalse(probe(200, "{\"status\":\"DOWN\"}"));
    }

    @Test
    void rejectsUnknownStatus() throws IOException {
        assertFalse(probe(200, "{\"status\":\"UNKNOWN\"}"));
    }

    @Test
    void rejectsUnavailableResponse() throws IOException {
        assertFalse(probe(503, "{\"status\":\"UP\"}"));
    }

    @Test
    void rejectsMalformedResponse() throws IOException {
        assertFalse(probe(200, "not json"));
    }

    @Test
    void rejectsNestedStatus() throws IOException {
        assertFalse(probe(
            200,
            "{\"details\":{\"status\":\"UP\"}}"
        ));
    }

    @Test
    void rejectsRedirect() throws IOException {
        assertFalse(probe(302, "{\"status\":\"UP\"}"));
    }

    @Test
    void rejectsUnsupportedProtocol() {
        assertFalse(ContainerHealthProbe.isHealthy(
            URI.create("file:/health")
        ));
    }

    private static boolean probe(int status, String body)
            throws IOException {

        HttpServer server = HttpServer.create(
            new InetSocketAddress("127.0.0.1", 0), 0
        );

        server.createContext("/health", exchange -> {
            byte[] response = body.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set(
                "Content-Type", "application/json"
            );

            if (status == 302) {
                exchange.getResponseHeaders().set("Location", "/healthy");
            }

            exchange.sendResponseHeaders(status, response.length);

            try (var output = exchange.getResponseBody()) {
                output.write(response);
            } finally {
                exchange.close();
            }
        });

        server.createContext("/healthy", exchange -> {
            byte[] response = "{\"status\":\"UP\"}"
                    .getBytes(StandardCharsets.UTF_8);

            exchange.sendResponseHeaders(200, response.length);

            try (var output = exchange.getResponseBody()) {
                output.write(response);
            } finally {
                exchange.close();
            }
        });

        server.start();

        try {
            URI endpoint = URI.create(
                "http://127.0.0.1:" +
                server.getAddress().getPort() +
                "/health"
            );

            return ContainerHealthProbe.isHealthy(endpoint);
        } finally {
            server.stop(0);
        }
    }
}

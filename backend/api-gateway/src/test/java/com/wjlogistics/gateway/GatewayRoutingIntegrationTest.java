package com.wjlogistics.gateway;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT
)
class GatewayRoutingIntegrationTest {

    private static final HttpServer IDENTITY =
            startUpstream("identity");

    private static final HttpServer OPERATIONS =
            startUpstream("operations");

    @LocalServerPort
    private int port;

    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    @DynamicPropertySource
    static void upstreamProperties(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "wjlogistics.gateway.identity-uri",
                () -> upstreamUri(IDENTITY));

        registry.add(
                "wjlogistics.gateway.operations-uri",
                () -> upstreamUri(OPERATIONS));
    }

    @AfterAll
    static void stopUpstreams() {

        IDENTITY.stop(0);
        OPERATIONS.stop(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth/csrf",
            "/api/v1/system/info"
    })
    void shouldRouteIdentityRequests(String path)
            throws Exception {

        var response = send(
                request(path).GET().build());

        assertEquals(200, response.statusCode());

        assertEquals(
                "identity",
                response.headers()
                        .firstValue("X-Test-Upstream")
                        .orElseThrow());

        assertEquals(
                "GET " + path,
                response.body());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/vehicles",
            "/api/v1/vehicles/count",
            "/api/v1/vehicles/123",
            "/api/v1/vehicles?page=1&size=10",
            "/api/v1/drivers",
            "/api/v1/drivers/123",
            "/api/v1/customers",
            "/api/v1/customers/123",
            "/api/v1/cargo",
            "/api/v1/cargo/123",
            "/api/v1/dispatches",
            "/api/v1/dispatches/123",
            "/api/v1/analytics/operations"
    })
    void shouldRouteOperationsWithoutRewritingPath(
            String path
    ) throws Exception {

        var response = send(
                request(path)
                        .header(
                                "Authorization",
                                "Bearer test-access-token")
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        assertEquals(
                "operations",
                response.headers()
                        .firstValue("X-Test-Upstream")
                        .orElseThrow());

        assertEquals(
                "GET " + path,
                response.body());

        assertEquals(
                "Bearer test-access-token",
                response.headers()
                        .firstValue("X-Test-Authorization")
                        .orElseThrow());
    }

    @Test
    void shouldForwardAuthenticationBodyAndCsrfHeaders()
            throws Exception {

        String body = """
                {"email":"test@example.test","password":"test-only"}
                """;

        var response = send(
                request("/api/v1/auth/login")
                        .header(
                                "Content-Type",
                                "application/json")
                        .header(
                                "Cookie",
                                "__Host-wj_csrf=test-cookie")
                        .header(
                                "X-XSRF-TOKEN",
                                "test-csrf")
                        .POST(
                                HttpRequest.BodyPublishers
                                        .ofString(body))
                        .build());

        assertEquals(200, response.statusCode());
        assertEquals(body, response.body());

        assertEquals(
                "__Host-wj_csrf=test-cookie",
                response.headers()
                        .firstValue("X-Test-Cookie")
                        .orElseThrow());

        assertEquals(
                "test-csrf",
                response.headers()
                        .firstValue("X-Test-Csrf")
                        .orElseThrow());
    }

    @Test
    void shouldPreserveRefreshCookieAndCacheHeaders()
            throws Exception {

        var response = send(
                request("/api/v1/auth/refresh")
                        .POST(
                                HttpRequest.BodyPublishers
                                        .noBody())
                        .build());

        assertEquals(200, response.statusCode());

        String cookie = response.headers()
                .firstValue("Set-Cookie")
                .orElseThrow();

        assertTrue(cookie.contains(
                "__Secure-wj_refresh=test-refresh"));

        assertTrue(cookie.contains("HttpOnly"));
        assertTrue(cookie.contains("Secure"));
        assertTrue(cookie.contains("SameSite=Lax"));

        assertTrue(cookie.contains(
                "Path=/api/v1/auth"));

        assertEquals(
                "no-store",
                response.headers()
                        .firstValue("Cache-Control")
                        .orElseThrow());
    }

    @Test
    void shouldPreserveMultipleSetCookieHeaders()
            throws Exception {

        var response = send(
                request("/api/v1/auth/csrf")
                        .GET()
                        .build());

        var cookies = response.headers()
                .allValues("Set-Cookie");

        assertEquals(2, cookies.size());

        assertTrue(cookies.stream().anyMatch(
                cookie -> cookie.startsWith(
                        "__Host-wj_csrf=")));

        assertTrue(cookies.stream().anyMatch(
                cookie -> cookie.startsWith(
                        "test-secondary=")));
    }

    @Test
    void shouldPreserveVehicleCreationStatus()
            throws Exception {

        String body = """
                {"licensePlate":"GWY1A23"}
                """;

        var response = send(
                request("/api/v1/vehicles")
                        .header(
                                "Content-Type",
                                "application/json")
                        .header(
                                "Authorization",
                                "Bearer test-access-token")
                        .POST(
                                HttpRequest.BodyPublishers
                                        .ofString(body))
                        .build());

        assertEquals(201, response.statusCode());

        assertEquals(body, response.body());

        assertEquals(
                "operations",
                response.headers()
                        .firstValue("X-Test-Upstream")
                        .orElseThrow());
    }

    @Test
    void shouldPreserveUnauthorizedStatus()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .GET()
                        .build());

        assertEquals(401, response.statusCode());

        assertEquals(
                "Bearer",
                response.headers()
                        .firstValue("WWW-Authenticate")
                        .orElseThrow());
    }

    @Test
    void shouldPreserveForbiddenStatus()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .header(
                                "Authorization",
                                "Bearer forbidden")
                        .GET()
                        .build());

        assertEquals(403, response.statusCode());
    }

    @Test
    void shouldPreserveUpstreamFailureStatus()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles/failure")
                        .header(
                                "Authorization",
                                "Bearer test-access-token")
                        .GET()
                        .build());

        assertEquals(503, response.statusCode());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/unknown",
            "/api/v1/finance",
            "/api/v1/tracking",
            "/actuator/env",
            "/actuator/gateway/routes",
            "/internal/admin"
    })
    void shouldNotRouteUnconfiguredPaths(String path)
            throws Exception {

        var response = send(
                request(path).GET().build());

        assertEquals(404, response.statusCode());

        assertTrue(response.headers()
                .firstValue("X-Test-Upstream")
                .isEmpty());
    }

    @Test
    void shouldExposeMinimalGatewayHealth()
            throws Exception {

        var response = send(
                request("/actuator/health")
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        assertTrue(response.body().contains("UP"));

        assertFalse(response.body().contains(
                "components"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth/login",
            "/api/v1/vehicles",
            "/api/v1/drivers",
            "/api/v1/customers",
            "/api/v1/cargo",
            "/api/v1/dispatches",
            "/api/v1/analytics/operations"
    })
    void shouldHandleTrustedCorsPreflightLocally(
            String path
    ) throws Exception {

        var response = send(
                request(path)
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .header(
                                "Access-Control-Request-Method",
                                "POST")
                        .header(
                                "Access-Control-Request-Headers",
                                "authorization,content-type,x-xsrf-token")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(200, response.statusCode());

        assertEquals(
                "https://localhost:5173",
                response.headers()
                        .firstValue("Access-Control-Allow-Origin")
                        .orElseThrow());

        assertEquals(
                "true",
                response.headers()
                        .firstValue("Access-Control-Allow-Credentials")
                        .orElseThrow());

        assertTrue(response.headers()
                .firstValue("X-Test-Upstream")
                .isEmpty());

        assertValidCorrelation(response);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://untrusted.example.test",
            "http://localhost:5173",
            "https://localhost:5174",
            "null"
    })
    void shouldRejectUntrustedCorsOrigins(String origin)
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .header("Origin", origin)
                        .header(
                                "Access-Control-Request-Method",
                                "GET")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(403, response.statusCode());

        assertTrue(response.headers()
                .firstValue("Access-Control-Allow-Origin")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("X-Test-Upstream")
                .isEmpty());

        assertValidCorrelation(response);
    }

    @Test
    void shouldRejectUntrustedActualCorsRequest()
            throws Exception {

        var response = send(
                request("/api/v1/auth/csrf")
                        .header(
                                "Origin",
                                "https://untrusted.example.test")
                        .GET()
                        .build());

        assertEquals(403, response.statusCode());

        assertTrue(response.headers()
                .firstValue("X-Test-Upstream")
                .isEmpty());
    }

    @Test
    void shouldRejectUnapprovedPreflightHeader()
            throws Exception {

        var response = send(
                request("/api/v1/auth/login")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .header(
                                "Access-Control-Request-Method",
                                "POST")
                        .header(
                                "Access-Control-Request-Headers",
                                "x-user-role")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(403, response.statusCode());
    }

    @Test
    void shouldRejectUnapprovedPreflightMethod()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .header(
                                "Access-Control-Request-Method",
                                "TRACE")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(403, response.statusCode());
    }

    @Test
    void shouldRejectPreflightForUnconfiguredRoute()
            throws Exception {

        var response = send(
                request("/api/v1/finance")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .header(
                                "Access-Control-Request-Method",
                                "GET")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(403, response.statusCode());
    }

    @Test
    void shouldPreserveCorsOnAuthorizedOperationsResponse()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .header(
                                "Authorization",
                                "Bearer test-access-token")
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        assertEquals(
                List.of("https://localhost:5173"),
                response.headers()
                        .allValues("Access-Control-Allow-Origin"));

        assertEquals(
                List.of("true"),
                response.headers()
                        .allValues("Access-Control-Allow-Credentials"));
    }

    @Test
    void shouldPreserveCorsOnUnauthorizedResponse()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .GET()
                        .build());

        assertEquals(401, response.statusCode());

        assertEquals(
                "https://localhost:5173",
                response.headers()
                        .firstValue("Access-Control-Allow-Origin")
                        .orElseThrow());

        assertValidCorrelation(response);
    }

    @Test
    void shouldDeduplicateIdentityCorsHeaders()
            throws Exception {

        var response = send(
                request("/api/v1/auth/csrf")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        assertEquals(
                List.of("https://localhost:5173"),
                response.headers()
                        .allValues("Access-Control-Allow-Origin"));

        assertEquals(
                List.of("true"),
                response.headers()
                        .allValues("Access-Control-Allow-Credentials"));

        assertTrue(response.headers()
                .firstValue("Access-Control-Expose-Headers")
                .orElseThrow()
                .contains("X-Correlation-ID"));

        assertEquals(
                2,
                response.headers()
                        .allValues("Set-Cookie")
                        .size());
    }

    @Test
    void shouldForwardGeneratedCorrelationId()
            throws Exception {

        var response = send(
                request("/api/v1/auth/csrf")
                        .GET()
                        .build());

        String correlationId =
                assertValidCorrelation(response);

        assertEquals(
                correlationId,
                response.headers()
                        .firstValue("X-Test-Correlation")
                        .orElseThrow());
    }

    @Test
    void shouldReplaceClientSuppliedCorrelationId()
            throws Exception {

        var response = send(
                request("/api/v1/auth/csrf")
                        .header(
                                "X-Correlation-ID",
                                "untrusted-client-value")
                        .GET()
                        .build());

        String correlationId =
                assertValidCorrelation(response);

        assertNotEquals(
                "untrusted-client-value",
                correlationId);

        assertEquals(
                correlationId,
                response.headers()
                        .firstValue("X-Test-Correlation")
                        .orElseThrow());
    }

    @Test
    void shouldGenerateDistinctCorrelationIds()
            throws Exception {

        var first = send(
                request("/api/v1/auth/csrf")
                        .GET()
                        .build());

        var second = send(
                request("/api/v1/auth/csrf")
                        .GET()
                        .build());

        assertNotEquals(
                assertValidCorrelation(first),
                assertValidCorrelation(second));
    }

    @Test
    void shouldSanitizeUntrustedIdentityHeaders()
            throws Exception {

        var response = send(
                request("/api/v1/vehicles")
                        .header(
                                "Authorization",
                                "Bearer test-access-token")
                        .header(
                                "X-User-Id",
                                "forged-user")
                        .header(
                                "X-User-Role",
                                "ADMIN")
                        .header(
                                "X-Authenticated-User",
                                "forged-user")
                        .header(
                                "X-Authenticated-Roles",
                                "ADMIN")
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        assertTrue(response.headers()
                .firstValue("X-Test-User-Id")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("X-Test-User-Role")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("X-Test-Authenticated-User")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("X-Test-Authenticated-Roles")
                .isEmpty());

        assertEquals(
                "Bearer test-access-token",
                response.headers()
                        .firstValue("X-Test-Authorization")
                        .orElseThrow());
    }

    @Test
    void shouldDiscardSpoofedForwardingMetadata()
            throws Exception {

        var response = send(
                request("/api/v1/auth/csrf")
                        .header(
                                "Forwarded",
                                "for=203.0.113.99")
                        .header(
                                "X-Forwarded-For",
                                "203.0.113.99")
                        .header(
                                "X-Forwarded-Host",
                                "forged.example.test")
                        .header(
                                "X-Real-IP",
                                "203.0.113.99")
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        for (String name : List.of(
                "X-Test-Forwarded",
                "X-Test-Forwarded-For",
                "X-Test-Forwarded-Host",
                "X-Test-Real-IP")) {

            String value = response.headers()
                    .firstValue(name)
                    .orElse("");

            assertFalse(value.contains("203.0.113.99"));
            assertFalse(value.contains("forged.example.test"));
        }
    }

    @Test
    void shouldReturnCorrelationIdForUnknownRoute()
            throws Exception {

        var response = send(
                request("/api/v1/unknown")
                        .GET()
                        .build());

        assertEquals(404, response.statusCode());

        assertValidCorrelation(response);
    }

    private static String assertValidCorrelation(
            HttpResponse<String> response
    ) {

        var values = response.headers()
                .allValues("X-Correlation-ID");

        assertEquals(1, values.size());

        String value = values.getFirst();

        assertEquals(
                value,
                java.util.UUID.fromString(value).toString());

        return value;
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/tracking",
            "/api/v1/vehicles-extra",
            "/actuator/env",
            "/internal/admin"
    })
    void shouldRejectUnconfiguredPreflightWithoutCorsHeaders(
            String path
    ) throws Exception {

        var response = send(
                request(path)
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .header(
                                "Access-Control-Request-Method",
                                "GET")
                        .method(
                                "OPTIONS",
                                HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(403, response.statusCode());

        assertTrue(response.headers()
                .firstValue("Access-Control-Allow-Origin")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("Access-Control-Allow-Credentials")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("X-Test-Upstream")
                .isEmpty());

        assertValidCorrelation(response);
    }

    @Test
    void shouldKeepUnknownActualCorsRequestUnrouted()
            throws Exception {

        var response = send(
                request("/api/v1/finance")
                        .header(
                                "Origin",
                                "https://localhost:5173")
                        .GET()
                        .build());

        assertEquals(404, response.statusCode());

        assertTrue(response.headers()
                .firstValue("Access-Control-Allow-Origin")
                .isEmpty());

        assertTrue(response.headers()
                .firstValue("X-Test-Upstream")
                .isEmpty());

        assertValidCorrelation(response);
    }

    @Test
    void shouldKeepDemoAdmissionDisabledByDefault() throws Exception {
        var response = send(request("/api/demo/v1/session")
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        assertEquals(404, response.statusCode());
        assertTrue(response.headers().firstValue("X-Test-Upstream").isEmpty());
    }

    private HttpRequest.Builder request(String path) {

        return HttpRequest.newBuilder()
                .uri(URI.create(
                        "http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(20));
    }

    private HttpResponse<String> send(HttpRequest request)
            throws Exception {

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString());
    }

    private static String upstreamUri(HttpServer server) {

        return "http://127.0.0.1:"
                + server.getAddress().getPort();
    }

    private static HttpServer startUpstream(String name) {

        try {

            HttpServer server = HttpServer.create(
                    new InetSocketAddress(
                            "127.0.0.1", 0),
                    0);

            server.createContext(
                    "/",
                    exchange -> handle(exchange, name));

            server.start();

            return server;

        } catch (IOException exception) {

            throw new IllegalStateException(
                    "Unable to start test upstream",
                    exception);
        }
    }

    private static void handle(
            HttpExchange exchange,
            String upstream
    ) throws IOException {

        try {

            String path =
                    exchange.getRequestURI().getPath();

            String method =
                    exchange.getRequestMethod();

            String authorization =
                    exchange.getRequestHeaders()
                            .getFirst("Authorization");

            String cookie =
                    exchange.getRequestHeaders()
                            .getFirst("Cookie");

            String csrf =
                    exchange.getRequestHeaders()
                            .getFirst("X-XSRF-TOKEN");

            var headers = exchange.getResponseHeaders();

            headers.set("X-Test-Upstream", upstream);

            String correlationId =
                    exchange.getRequestHeaders()
                            .getFirst("X-Correlation-ID");

            if (correlationId != null) {

                headers.set(
                        "X-Test-Correlation",
                        correlationId);

                headers.set(
                        "X-Correlation-ID",
                        "untrusted-upstream-value");
            }

            for (String header : List.of(
                    "X-User-Id",
                    "X-User-Role",
                    "X-Authenticated-User",
                    "X-Authenticated-Roles",
                    "Forwarded",
                    "X-Forwarded-For",
                    "X-Forwarded-Host",
                    "X-Real-IP")) {

                String value =
                        exchange.getRequestHeaders()
                                .getFirst(header);

                if (value != null) {

                    headers.set(
                            "X-Test-" + header.replaceFirst("^X-", ""),
                            value);
                }
            }

            String origin =
                    exchange.getRequestHeaders()
                            .getFirst("Origin");

            if ("identity".equals(upstream)
                    && "https://localhost:5173".equals(origin)) {

                headers.add(
                        "Access-Control-Allow-Origin",
                        origin);

                headers.add(
                        "Access-Control-Allow-Credentials",
                        "true");
            }

            if (authorization != null) {
                headers.set(
                        "X-Test-Authorization",
                        authorization);
            }

            if (cookie != null) {
                headers.set("X-Test-Cookie", cookie);
            }

            if (csrf != null) {
                headers.set("X-Test-Csrf", csrf);
            }

            int status = 200;

            byte[] requestBody =
                    exchange.getRequestBody()
                            .readAllBytes();

            String body = method + " "
                    + exchange.getRequestURI();

            if (requestBody.length > 0) {

                body = new String(
                        requestBody,
                        StandardCharsets.UTF_8);
            }

            if ("operations".equals(upstream)) {

                if (authorization == null) {

                    status = 401;

                    headers.set(
                            "WWW-Authenticate",
                            "Bearer");

                } else if (
                        "Bearer forbidden"
                                .equals(authorization)) {

                    status = 403;

                } else if (
                        path.endsWith("/failure")) {

                    status = 503;

                } else if (
                        "POST".equals(method)) {

                    status = 201;
                }
            }

            if (path.equals("/api/v1/auth/csrf")) {

                headers.add(
                        "Set-Cookie",
                        "__Host-wj_csrf=test; Path=/; Secure; HttpOnly");

                headers.add(
                        "Set-Cookie",
                        "test-secondary=test; Path=/; Secure");
            }

            if (path.equals("/api/v1/auth/refresh")) {

                headers.add(
                        "Set-Cookie",
                        "__Secure-wj_refresh=test-refresh; "
                                + "Path=/api/v1/auth; "
                                + "Secure; HttpOnly; SameSite=Lax");

                headers.set(
                        "Cache-Control",
                        "no-store");
            }

            byte[] bytes =
                    body.getBytes(StandardCharsets.UTF_8);

            headers.set(
                    "Content-Type",
                    "text/plain; charset=UTF-8");

            exchange.sendResponseHeaders(
                    status, bytes.length);

            exchange.getResponseBody().write(bytes);

        } finally {

            exchange.close();
        }
    }
}

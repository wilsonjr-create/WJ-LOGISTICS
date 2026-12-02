package com.wjlogistics.backend.shared.security.http;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1"
)
@Testcontainers
class RealHttpSecurityIntegrationTest
        extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    private static final String LOGIN =
            "/api/v1/auth/login";

    private static final String CSRF =
            "/api/v1/auth/csrf";

    private static final String LOGIN_BODY = """
            {
                "email": "nonexistent@example.test",
                "password": "DiagnosticOnly123!"
            }
            """;

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper =
            new ObjectMapper();

    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    @Test
    void shouldPreserveForbiddenStatusWhenCsrfIsMissing()
            throws Exception {

        var response = send(
                request(LOGIN)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                LOGIN_BODY))
                        .build());

        assertEquals(403, response.statusCode());

        assertNoStore(response);

        assertTrue(response.headers()
                .firstValue("WWW-Authenticate")
                .isEmpty());
    }

    @Test
    void shouldPreserveForbiddenStatusWhenCsrfIsInvalid()
            throws Exception {

        var csrf = obtainCsrf();

        var response = send(
                request(LOGIN)
                        .header("Content-Type", "application/json")
                        .header("Cookie", csrf.cookie())
                        .header(csrf.headerName(), "invalid-token")
                        .POST(HttpRequest.BodyPublishers.ofString(
                                LOGIN_BODY))
                        .build());

        assertEquals(403, response.statusCode());

        assertNoStore(response);

        assertTrue(response.headers()
                .firstValue("WWW-Authenticate")
                .isEmpty());
    }

    @Test
    void shouldReachAuthenticationWhenCsrfIsValid()
            throws Exception {

        var csrf = obtainCsrf();

        var response = send(
                request(LOGIN)
                        .header("Content-Type", "application/json")
                        .header("Cookie", csrf.cookie())
                        .header(csrf.headerName(), csrf.token())
                        .POST(HttpRequest.BodyPublishers.ofString(
                                LOGIN_BODY))
                        .build());

        assertEquals(401, response.statusCode());

        var body = objectMapper.readTree(response.body());

        assertEquals(
                "INVALID_CREDENTIALS",
                body.path("code").asString());

        assertNoStore(response);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/auth/refresh",
            "/api/v1/auth/logout"
    })
    void shouldPreserveForbiddenForOtherCsrfProtectedEndpoints(
            String path
    ) throws Exception {

        var response = send(
                request(path)
                        .POST(HttpRequest.BodyPublishers.noBody())
                        .build());

        assertEquals(403, response.statusCode());

        assertNoStore(response);
    }

    @Test
    void shouldRejectDirectAnonymousErrorRequest()
            throws Exception {

        var response = send(
                request("/error")
                        .GET()
                        .build());

        assertEquals(401, response.statusCode());

        assertTrue(response.headers()
                .firstValue("WWW-Authenticate")
                .isPresent());
    }

    @Test
    void shouldKeepProtectedEndpointsProtected()
            throws Exception {

        var response = send(
                request("/api/v1/system/info")
                        .GET()
                        .build());

        assertEquals(401, response.statusCode());
    }

    private HttpRequest.Builder request(String path) {

        return HttpRequest.newBuilder()
                .uri(URI.create(
                        "http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json");
    }

    private HttpResponse<String> send(HttpRequest request)
            throws Exception {

        return client.send(
                request,
                HttpResponse.BodyHandlers.ofString());
    }

    private CsrfCredentials obtainCsrf() throws Exception {

        var response = send(
                request(CSRF)
                        .GET()
                        .build());

        assertEquals(200, response.statusCode());

        var body = objectMapper.readTree(response.body());

        String token = body.path("token").asString();

        String headerName =
                body.path("headerName").asString();

        assertFalse(token.isBlank());
        assertEquals("X-XSRF-TOKEN", headerName);

        String cookie = response.headers()
                .allValues("Set-Cookie")
                .stream()
                .filter(value ->
                        value.startsWith("__Host-wj_csrf="))
                .findFirst()
                .orElseThrow()
                .split(";", 2)[0];

        return new CsrfCredentials(
                cookie, headerName, token);
    }

    private static void assertNoStore(
            HttpResponse<String> response
    ) {

        assertTrue(response.headers()
                .allValues("Cache-Control")
                .stream()
                .anyMatch(value -> value.contains("no-store")));
    }

    private record CsrfCredentials(
            String cookie,
            String headerName,
            String token
    ) {

        @Override
        public String toString() {
            return "CsrfCredentials[REDACTED]";
        }
    }
}

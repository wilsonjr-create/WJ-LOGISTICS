package com.wjlogistics.backend.identity.demo.infrastructure;

import com.wjlogistics.demo.http.DemoHttpServer;

import com.jayway.jsonpath.JsonPath;

import org.flywaydb.core.Flyway;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.InetAddress;
import java.net.URI;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class DemoHttpServerIntegrationTest {

    private static final String APP_PASSWORD = "a".repeat(64);

    private static final String SESSION_PATH =
            "/api/demo/v1/session";

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {

        postgres.withDatabaseName("wj_demo");
        postgres.withUsername("wj_demo");
        postgres.withPassword("demo_http_fixture_owner");
    }

    private static JdbcTemplate owner;

    @BeforeAll
    static void prepareDatabase() {

        var source = new DriverManagerDataSource(
                postgres.getJdbcUrl(),
                postgres.getUsername(),
                postgres.getPassword()
        );

        Flyway.configure()
                .dataSource(source)
                .locations("classpath:db/demo-migration")
                .defaultSchema("public")
                .schemas("public")
                .cleanDisabled(true)
                .load()
                .migrate();

        owner = new JdbcTemplate(source);

        owner.execute("""
                CREATE ROLE wj_demo_app
                    LOGIN
                    NOSUPERUSER
                    NOCREATEDB
                    NOCREATEROLE
                    NOINHERIT
                    NOREPLICATION
                    NOBYPASSRLS
                    CONNECTION LIMIT 10
                    PASSWORD '%s'
                """.formatted(APP_PASSWORD));

        owner.execute("""
                REVOKE ALL ON DATABASE wj_demo FROM PUBLIC
                """);

        owner.execute("""
                GRANT CONNECT ON DATABASE wj_demo
                TO wj_demo_app
                """);

        owner.execute("""
                REVOKE ALL ON SCHEMA public FROM PUBLIC
                """);

        owner.execute("""
                GRANT USAGE ON SCHEMA public TO wj_demo_app
                """);

        owner.execute("""
                GRANT SELECT ON demo_admission_gate
                TO wj_demo_app
                """);

        owner.execute("""
                GRANT UPDATE (id) ON demo_admission_gate
                TO wj_demo_app
                """);

        owner.execute("""
                GRANT SELECT ON demo_sessions
                TO wj_demo_app
                """);

        owner.execute("""
                GRANT INSERT (
                    workspace_id,
                    credential_digest,
                    created_at,
                    expires_at
                )
                ON demo_sessions TO wj_demo_app
                """);

        owner.execute("""
                GRANT UPDATE (revoked_at)
                ON demo_sessions TO wj_demo_app
                """);
    }

    @BeforeEach
    void cleanFixtures() {

        owner.update("DELETE FROM demo_sessions");
    }

    private DemoRuntime openRuntime() {

        return DemoRuntime.openForDatabase(
                postgres.getJdbcUrl(),
                APP_PASSWORD
        );
    }

    private DemoHttpServer startServer(DemoRuntime runtime)
            throws Exception {

        return DemoHttpServer.start(
                runtime.sessions(), runtime::isReady,
                InetAddress.getByName("127.0.0.1"),
                0
        );
    }

    private HttpResponse<String> request(
            HttpClient client,
            DemoHttpServer server,
            String method,
            String path,
            String credential
    ) throws Exception {

        var builder = HttpRequest.newBuilder(
                URI.create(
                        "http://127.0.0.1:"
                                + server.port()
                                + path
                )
        )
                .timeout(Duration.ofSeconds(10))
                .method(
                        method,
                        HttpRequest.BodyPublishers.noBody()
                );

        if (credential != null) {

            builder.header(
                    "Authorization",
                    "Bearer " + credential
            );
        }

        return client.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private static String field(
            HttpResponse<String> response,
            String name
    ) {

        return JsonPath.read(
                response.body(),
                "$." + name
        );
    }

    private static void assertNoStore(
            HttpResponse<String> response
    ) {

        assertEquals(
                "no-store",
                response.headers()
                        .firstValue("Cache-Control")
                        .orElseThrow()
        );
    }

    @Test
    void performsRealHttpSessionLifecycleWithPostgreSQL()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            var created = request(
                    client, server, "POST",
                    SESSION_PATH, null
            );

            assertEquals(201, created.statusCode());
            assertNoStore(created);

            String credential = field(
                    created, "credential"
            );

            String workspace = field(
                    created, "workspaceId"
            );

            Instant start = Instant.parse(
                    field(created, "createdAt")
            );

            Instant expires = Instant.parse(
                    field(created, "expiresAt")
            );

            assertTrue(
                    credential.matches(
                            "wj_demo_[A-Za-z0-9_-]{43}"
                    )
            );

            assertEquals(
                    Duration.ofMinutes(30),
                    Duration.between(start, expires)
            );

            String digest = owner.queryForObject(
                    """
                    SELECT credential_digest
                    FROM demo_sessions
                    WHERE workspace_id = ?
                    """,
                    String.class,
                    UUID.fromString(workspace)
            );

            String expectedDigest =
                    HexFormat.of().formatHex(
                            MessageDigest
                                    .getInstance("SHA-256")
                                    .digest(credential.getBytes(
                                            StandardCharsets.US_ASCII
                                    ))
                    );

            assertEquals(expectedDigest, digest);
            assertNotEquals(credential, digest);

            var authorized = request(
                    client, server, "GET",
                    SESSION_PATH, credential
            );

            assertEquals(200, authorized.statusCode());
            assertNoStore(authorized);

            assertEquals(
                    workspace,
                    field(authorized, "workspaceId")
            );

            assertFalse(
                    authorized.body().contains(credential)
            );

            var revoked = request(
                    client, server, "DELETE",
                    SESSION_PATH, credential
            );

            assertEquals(204, revoked.statusCode());
            assertNoStore(revoked);

            assertEquals(
                    401,
                    request(
                            client, server, "GET",
                            SESSION_PATH, credential
                    ).statusCode()
            );

            assertEquals(
                    1,
                    owner.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM demo_sessions
                            WHERE revoked_at IS NOT NULL
                            """,
                            Integer.class
                    )
            );
        }
    }

    @Test
    void isolatesIndependentVisitorsOverRealHttp()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            var first = request(
                    client, server, "POST",
                    SESSION_PATH, null
            );

            var second = request(
                    client, server, "POST",
                    SESSION_PATH, null
            );

            assertEquals(201, first.statusCode());
            assertEquals(201, second.statusCode());

            String firstToken =
                    field(first, "credential");

            String secondToken =
                    field(second, "credential");

            String firstWorkspace =
                    field(first, "workspaceId");

            String secondWorkspace =
                    field(second, "workspaceId");

            assertNotEquals(firstToken, secondToken);

            assertNotEquals(
                    firstWorkspace, secondWorkspace
            );

            var attemptedOverride = request(
                    client, server, "GET",
                    SESSION_PATH
                            + "?workspaceId="
                            + secondWorkspace,
                    firstToken
            );

            assertEquals(
                    200, attemptedOverride.statusCode()
            );

            assertEquals(
                    firstWorkspace,
                    field(attemptedOverride, "workspaceId")
            );

            assertEquals(
                    204,
                    request(
                            client, server, "DELETE",
                            SESSION_PATH, firstToken
                    ).statusCode()
            );

            assertEquals(
                    401,
                    request(
                            client, server, "GET",
                            SESSION_PATH, firstToken
                    ).statusCode()
            );

            var secondStillActive = request(
                    client, server, "GET",
                    SESSION_PATH, secondToken
            );

            assertEquals(
                    200, secondStillActive.statusCode()
            );

            assertEquals(
                    secondWorkspace,
                    field(secondStillActive, "workspaceId")
            );
        }
    }

    @Test
    void enforcesCapacityAndReleasesRevokedLease()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            String firstToken = null;

            for (int index = 0; index < 20; index++) {

                var response = request(
                        client, server, "POST",
                        SESSION_PATH, null
                );

                assertEquals(
                        201, response.statusCode()
                );

                if (index == 0) {

                    firstToken = field(
                            response, "credential"
                    );
                }
            }

            var rejected = request(
                    client, server, "POST",
                    SESSION_PATH, null
            );

            assertEquals(503, rejected.statusCode());

            assertEquals(
                    "demo_capacity_reached",
                    field(rejected, "error")
            );

            assertEquals(
                    "30",
                    rejected.headers()
                            .firstValue("Retry-After")
                            .orElseThrow()
            );

            assertEquals(
                    204,
                    request(
                            client, server, "DELETE",
                            SESSION_PATH, firstToken
                    ).statusCode()
            );

            assertEquals(
                    201,
                    request(
                            client, server, "POST",
                            SESSION_PATH, null
                    ).statusCode()
            );

            assertEquals(
                    20,
                    owner.queryForObject(
                            """
                            SELECT COUNT(*)
                            FROM demo_sessions
                            WHERE revoked_at IS NULL
                              AND expires_at > now()
                            """,
                            Integer.class
                    )
            );
        }
    }

    @Test
    void rejectsPrivateAndUnknownRoutes()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            assertEquals(
                    404,
                    request(
                            client, server, "POST",
                            "/api/v1/auth/login", null
                    ).statusCode()
            );

            assertEquals(
                    404,
                    request(
                            client, server, "POST",
                            "/api/v1/auth/refresh", null
                    ).statusCode()
            );

            assertEquals(
                    404,
                    request(
                            client, server, "GET",
                            "/actuator/env", null
                    ).statusCode()
            );

            assertEquals(
                    401,
                    request(
                            client, server, "GET",
                            SESSION_PATH, "private.jwt.token"
                    ).statusCode()
            );

            assertEquals(
                    401,
                    request(
                            client, server, "GET",
                            SESSION_PATH, null
                    ).statusCode()
            );

            assertEquals(
                    0,
                    owner.queryForObject(
                            "SELECT COUNT(*) FROM demo_sessions",
                            Integer.class
                    )
            );
        }
    }

    private static final String READINESS_PATH =
            "/internal/demo/ready";

    private static void assertReadiness(
            HttpResponse<String> response,
            int expectedStatus,
            String expectedState
    ) {

        assertEquals(
                expectedStatus, response.statusCode()
        );

        assertEquals(
                expectedState, field(response, "status")
        );

        assertEquals(
                "{\"status\":\"" + expectedState + "\"}",
                response.body()
        );

        assertNoStore(response);

        assertEquals(
                "no-cache",
                response.headers()
                        .firstValue("Pragma")
                        .orElseThrow()
        );

        assertEquals(
                "nosniff",
                response.headers()
                        .firstValue("X-Content-Type-Options")
                        .orElseThrow()
        );
    }

    @Test
    void reportsReadinessWithRealRestrictedPostgreSQL()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            assertTrue(runtime.isReady());

            assertReadiness(
                    request(
                            client, server, "GET",
                            READINESS_PATH, null
                    ),
                    200,
                    "ready"
            );

            assertEquals(
                    405,
                    request(
                            client, server, "POST",
                            READINESS_PATH, null
                    ).statusCode()
            );

            assertEquals(
                    0,
                    owner.queryForObject(
                            "SELECT COUNT(*) FROM demo_sessions",
                            Integer.class
                    )
            );
        }
    }

    private static List<Thread> poolWorkers() {

        return Thread.getAllStackTraces()
                .keySet()
                .stream()
                .filter(thread -> thread.getName()
                        .startsWith("WjDemoRuntimePool:"))
                .toList();
    }

    @Test
    void createsPoolWorkersWithRuntimeClassLoader() {

        var caller = Thread.currentThread();
        var original = caller.getContextClassLoader();
        var requestLoader = new ClassLoader(original) {};

        try {

            caller.setContextClassLoader(requestLoader);

            var factory = DemoRuntime.poolThreadFactory();

            var first = factory.newThread(() -> {});
            var second = factory.newThread(() -> {});

            assertSame(
                    DemoRuntime.class.getClassLoader(),
                    first.getContextClassLoader()
            );

            assertNotSame(
                    requestLoader,
                    first.getContextClassLoader()
            );

            assertTrue(first.isDaemon());
            assertTrue(second.isDaemon());

            assertTrue(first.getName()
                    .startsWith("WjDemoRuntimePool:worker-"));

            assertNotEquals(first.getName(), second.getName());

            assertFalse(first.isAlive());
            assertFalse(second.isAlive());

        } finally {

            caller.setContextClassLoader(original);
        }
    }

    @Test
    void reportsUnavailableAndRecoversDatabaseConnectivity()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            assertReadiness(
                    request(
                            client, server, "GET",
                            READINESS_PATH, null
                    ),
                    200,
                    "ready"
            );

            // Only the disposable Testcontainers database
            // is modified. The live database is never used.
            owner.execute(
                    "ALTER ROLE wj_demo_app NOLOGIN"
            );

            try {

                owner.execute("""
                        SELECT pg_terminate_backend(pid)
                        FROM pg_stat_activity
                        WHERE usename = 'wj_demo_app'
                        """);

                assertReadiness(
                        request(
                                client, server, "GET",
                                READINESS_PATH, null
                        ),
                        503,
                        "unavailable"
                );

            } finally {

                owner.execute(
                        "ALTER ROLE wj_demo_app LOGIN"
                );
            }

            long deadline = System.nanoTime()
                    + Duration.ofSeconds(30).toNanos();

            HttpResponse<String> recovered;

            do {

                recovered = request(
                        client, server, "GET",
                        READINESS_PATH, null
                );

                if (recovered.statusCode() == 200) {
                    break;
                }

                assertReadiness(
                        recovered, 503, "unavailable"
                );

                Thread.sleep(250);

            } while (System.nanoTime() < deadline);

            assertReadiness(
                    recovered, 200, "ready"
            );

            assertEquals(
                    0,
                    owner.queryForObject(
                            "SELECT COUNT(*) FROM demo_sessions",
                            Integer.class
                    )
            );

            var workers = poolWorkers();

            assertFalse(workers.isEmpty());

            for (var worker : workers) {

                assertSame(
                        DemoRuntime.class.getClassLoader(),
                        worker.getContextClassLoader()
                );

                assertTrue(worker.isDaemon());
            }
        }

        long shutdownDeadline = System.nanoTime()
                + Duration.ofSeconds(5).toNanos();

        while (!poolWorkers().isEmpty()
                && System.nanoTime() < shutdownDeadline) {

            Thread.sleep(25);
        }

        assertTrue(
                poolWorkers().isEmpty(),
                () -> "Pool workers still running: "
                        + poolWorkers()
        );
    }

    @Test
    void sanitizesUnexpectedReadinessExceptions()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = DemoHttpServer.start(
                        runtime.sessions(),
                        () -> {
                            throw new IllegalStateException(
                                    "synthetic-sensitive-detail"
                            );
                        },
                        InetAddress.getByName("127.0.0.1"),
                        0
                );
                var client = HttpClient.newHttpClient()
        ) {

            var response = request(
                    client, server, "GET",
                    READINESS_PATH, null
            );

            assertReadiness(
                    response, 503, "unavailable"
            );

            assertFalse(
                    response.body().contains(
                            "synthetic-sensitive-detail"
                    )
            );

            assertEquals(
                    401,
                    request(
                            client, server, "GET",
                            SESSION_PATH, null
                    ).statusCode()
            );
        }
    }

    @Test
    void rejectsExcessAdmissionWithoutBlockingExistingVisitors()
            throws Exception {

        try (
                var runtime = openRuntime();
                var server = startServer(runtime);
                var client = HttpClient.newHttpClient()
        ) {

            String firstToken = null;

            for (int i = 0; i < 20; i++) {

                var response = request(
                        client, server, "POST", SESSION_PATH, null
                );

                assertEquals(201, response.statusCode());

                if (i == 0) {
                    firstToken = field(response, "credential");
                }
            }

            for (int i = 0; i < 10; i++) {

                var response = request(
                        client, server, "POST", SESSION_PATH, null
                );

                assertEquals(503, response.statusCode());

                assertEquals(
                        "demo_capacity_reached",
                        field(response, "error")
                );
            }

            var rejected = request(
                    client, server, "POST", SESSION_PATH, null
            );

            assertEquals(429, rejected.statusCode());

            assertEquals(
                    "demo_rate_limit_exceeded",
                    field(rejected, "error")
            );

            assertNoStore(rejected);

            assertEquals(
                    "no-cache",
                    rejected.headers()
                            .firstValue("Pragma").orElseThrow()
            );

            assertEquals(
                    "nosniff",
                    rejected.headers()
                            .firstValue("X-Content-Type-Options")
                            .orElseThrow()
            );

            long retry = Long.parseLong(
                    rejected.headers()
                            .firstValue("Retry-After").orElseThrow()
            );

            assertTrue(retry >= 1 && retry <= 60);

            assertEquals(
                    200,
                    request(
                            client, server, "GET",
                            SESSION_PATH, firstToken
                    ).statusCode()
            );

            assertEquals(
                    204,
                    request(
                            client, server, "DELETE",
                            SESSION_PATH, firstToken
                    ).statusCode()
            );

            assertEquals(
                    429,
                    request(
                            client, server, "POST",
                            SESSION_PATH + "?visitor=another", null
                    ).statusCode()
            );

            assertReadiness(
                    request(
                            client, server, "GET", READINESS_PATH, null
                    ),
                    200,
                    "ready"
            );

            assertEquals(
                    20,
                    owner.queryForObject(
                            "SELECT COUNT(*) FROM demo_sessions",
                            Integer.class
                    )
            );

            assertEquals(
                    19,
                    owner.queryForObject(
                            "SELECT COUNT(*) FROM demo_sessions WHERE revoked_at IS NULL",
                            Integer.class
                    )
            );
        }
    }

    @Test
    void closesIndependentServer()
            throws Exception {

        try (var runtime = openRuntime()) {

            var server = startServer(runtime);

            try {

                assertTrue(server.port() > 0);

            } finally {

                server.close();
            }

            assertThrows(
                    IllegalStateException.class,
                    server::port
            );

            assertDoesNotThrow(server::close);
        }
    }

    @Test
    void rejectsInvalidServerConfiguration()
            throws Exception {

        try (var runtime = openRuntime()) {

            InetAddress loopback =
                    InetAddress.getByName("127.0.0.1");

            assertThrows(
                    NullPointerException.class,
                    () -> DemoHttpServer.start(
                            null, runtime::isReady, loopback, 0
                    )
            );

            assertThrows(
                    NullPointerException.class,
                    () -> DemoHttpServer.start(
                            runtime.sessions(), runtime::isReady, null, 0
                    )
            );

            assertThrows(
                    NullPointerException.class,
                    () -> DemoHttpServer.start(
                            runtime.sessions(),
                            null,
                            loopback,
                            0
                    )
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> DemoHttpServer.start(
                            runtime.sessions(), runtime::isReady, loopback, -1
                    )
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> DemoHttpServer.start(
                            runtime.sessions(), runtime::isReady, loopback, 65536
                    )
            );
        }
    }
}

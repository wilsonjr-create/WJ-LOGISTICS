package com.wjlogistics.backend.identity.demo;

import com.wjlogistics.backend.identity.demo.application.DemoSessionService;
import com.wjlogistics.backend.identity.demo.application.IssuedDemoSession;
import com.wjlogistics.backend.identity.demo.domain.DemoSession;
import com.wjlogistics.backend.identity.demo.infrastructure.JdbcDemoSessionStore;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class DemoSessionIntegrationTest {

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_demo_session_test");
        postgres.withUsername("demo_test");
        postgres.withPassword("demo_test_password");
    }

    private static final Instant START =
            Instant.parse("2026-01-01T12:00:00Z");

    private static DriverManagerDataSource dataSource;
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {

        dataSource = new DriverManagerDataSource(
                postgres.getJdbcUrl(),
                postgres.getUsername(),
                postgres.getPassword()
        );

        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/demo-migration")
                .load()
                .migrate();

        jdbc = new JdbcTemplate(dataSource);
    }

    @BeforeEach
    void cleanSessionFixtures() {
        jdbc.update("DELETE FROM demo_sessions");
    }

    private DemoSessionService service(
            Instant instant,
            int capacity
    ) {

        return new DemoSessionService(
                new JdbcDemoSessionStore(dataSource),
                Clock.fixed(instant, ZoneOffset.UTC),
                capacity
        );
    }

    @Test
    void issuesOpaqueCredentialAndPersistsOnlyItsDigest()
            throws Exception {

        var service = service(START, 20);

        var issued = service.issue().orElseThrow();

        assertTrue(issued.credential().matches(
                "^wj_demo_[A-Za-z0-9_-]{43}$"));

        assertEquals(START, issued.session().createdAt());

        assertEquals(
                START.plus(Duration.ofMinutes(30)),
                issued.session().expiresAt()
        );

        assertFalse(
                issued.toString().contains(issued.credential())
        );

        String persisted = jdbc.queryForObject(
                """
                SELECT credential_digest
                FROM demo_sessions
                WHERE workspace_id = ?
                """,
                String.class,
                issued.session().workspaceId()
        );

        String expected = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(
                        issued.credential().getBytes(
                                StandardCharsets.US_ASCII
                        )
                )
        );

        assertEquals(expected, persisted);
        assertNotEquals(issued.credential(), persisted);

        assertEquals(
                issued.session(),
                service.authorize(issued.credential()).orElseThrow()
        );
    }

    @Test
    void isolatesVisitorIdentitiesAndRevocation() {

        var service = service(START, 20);

        var first = service.issue().orElseThrow();
        var second = service.issue().orElseThrow();

        assertNotEquals(
                first.session().workspaceId(),
                second.session().workspaceId()
        );

        assertNotEquals(first.credential(), second.credential());

        assertEquals(
                first.session(),
                service.authorize(first.credential()).orElseThrow()
        );

        assertEquals(
                second.session(),
                service.authorize(second.credential()).orElseThrow()
        );

        assertTrue(service.revoke(first.credential()));

        assertTrue(
                service.authorize(first.credential()).isEmpty()
        );

        assertEquals(
                second.session(),
                service.authorize(second.credential()).orElseThrow()
        );
    }

    @Test
    void rejectsMalformedAndUnknownCredentials() {

        var service = service(START, 20);

        for (String credential : new String[]{
                null,
                "",
                " ",
                "private.jwt.token",
                "wj_demo_short",
                "wj_demo_" + "A".repeat(43)
        }) {
            assertTrue(service.authorize(credential).isEmpty());
            assertFalse(service.revoke(credential));
        }

        assertEquals(
                0L,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM demo_sessions",
                        Long.class
                ).longValue()
        );
    }

    @Test
    void expiresExactlyAtDeadlineAndReleasesCapacity() {

        var original = service(START, 1);

        var issued = original.issue().orElseThrow();

        assertTrue(original.issue().isEmpty());

        var beforeExpiration = service(
                issued.session().expiresAt().minusMillis(1),
                1
        );

        assertTrue(
                beforeExpiration.authorize(
                        issued.credential()
                ).isPresent()
        );

        var atExpiration = service(
                issued.session().expiresAt(),
                1
        );

        assertTrue(
                atExpiration.authorize(
                        issued.credential()
                ).isEmpty()
        );

        assertFalse(atExpiration.revoke(issued.credential()));

        assertTrue(atExpiration.issue().isPresent());
    }

    @Test
    void revocationIsIdempotentAndReleasesCapacity() {

        var service = service(START, 1);
        var issued = service.issue().orElseThrow();

        assertTrue(service.issue().isEmpty());

        assertTrue(service.revoke(issued.credential()));
        assertFalse(service.revoke(issued.credential()));

        assertTrue(
                service.authorize(issued.credential()).isEmpty()
        );

        var next = service.issue().orElseThrow();

        assertNotEquals(
                issued.session().workspaceId(),
                next.session().workspaceId()
        );
    }

    @Test
    void enforcesCapacityAcrossConcurrentServiceInstances()
            throws Exception {

        int attempts = 8;
        int capacity = 2;

        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(attempts)) {

            var pending =
                    new ArrayList<Future<Optional<IssuedDemoSession>>>();

            for (int index = 0; index < attempts; index++) {

                pending.add(executor.submit(() -> {

                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "Concurrency barrier timed out");
                    }

                    return service(START, capacity).issue();
                }));
            }

            start.countDown();

            var admitted = new ArrayList<IssuedDemoSession>();

            for (var future : pending) {
                future.get(30, TimeUnit.SECONDS)
                        .ifPresent(admitted::add);
            }

            assertEquals(capacity, admitted.size());

            assertEquals(
                    capacity,
                    admitted.stream()
                            .map(item -> item.session().workspaceId())
                            .distinct()
                            .count()
            );

            assertEquals(
                    (long) capacity,
                    jdbc.queryForObject(
                            "SELECT COUNT(*) FROM demo_sessions",
                            Long.class
                    ).longValue()
            );
        }
    }

    @Test
    void databaseRejectsInvalidDigestAndExpiration() {

        String insert = """
                INSERT INTO demo_sessions (
                    workspace_id,
                    credential_digest,
                    created_at,
                    expires_at
                ) VALUES (?, ?, ?, ?)
                """;

        var createdAt = START.atOffset(ZoneOffset.UTC);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update(
                        insert,
                        UUID.randomUUID(),
                        "invalid-digest",
                        createdAt,
                        createdAt.plusMinutes(30)
                )
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update(
                        insert,
                        UUID.randomUUID(),
                        "a".repeat(64),
                        createdAt,
                        createdAt.plusMinutes(31)
                )
        );
    }

    @Test
    void databasePreventsReactivationAndRevocationRewrite() {

        var service = service(START, 20);
        var issued = service.issue().orElseThrow();

        assertTrue(service.revoke(issued.credential()));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update(
                        """
                        UPDATE demo_sessions
                        SET revoked_at = NULL
                        WHERE workspace_id = ?
                        """,
                        issued.session().workspaceId()
                )
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> jdbc.update(
                        """
                        UPDATE demo_sessions
                        SET revoked_at = revoked_at
                            + INTERVAL '1 second'
                        WHERE workspace_id = ?
                        """,
                        issued.session().workspaceId()
                )
        );

        assertEquals(
                1,
                jdbc.update(
                        """
                        UPDATE demo_sessions
                        SET revoked_at = revoked_at
                        WHERE workspace_id = ?
                        """,
                        issued.session().workspaceId()
                )
        );

        assertTrue(
                service.authorize(issued.credential()).isEmpty()
        );

        assertFalse(service.revoke(issued.credential()));
    }


    @Test
    void validatesDomainAndRejectsCredentialsBeforeIssuance() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service(START, 0)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new DemoSession(
                        UUID.randomUUID(),
                        START,
                        START
                )
        );

        var future = service(START.plusSeconds(60), 20)
                .issue().orElseThrow();

        var current = service(START, 20);

        assertTrue(
                current.authorize(future.credential()).isEmpty()
        );

        assertFalse(current.revoke(future.credential()));
    }
}

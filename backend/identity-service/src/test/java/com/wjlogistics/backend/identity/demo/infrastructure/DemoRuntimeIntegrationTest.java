package com.wjlogistics.backend.identity.demo.infrastructure;

import org.flywaydb.core.Flyway;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class DemoRuntimeIntegrationTest {

    // Synthetic fixture credential. Never used outside Testcontainers.
    private static final String APP_PASSWORD = "a".repeat(64);

    @Container
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wj_demo");
        postgres.withUsername("wj_demo");
        postgres.withPassword("demo_fixture_owner");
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
                GRANT SELECT ON demo_sessions TO wj_demo_app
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

    @Test
    void opensRestrictedRuntimeAndSupportsSessionLifecycle() {

        try (var runtime = openRuntime()) {

            var sessions = runtime.sessions();

            var first = sessions.issue().orElseThrow();
            var second = sessions.issue().orElseThrow();

            assertNotEquals(
                    first.session().workspaceId(),
                    second.session().workspaceId()
            );

            assertEquals(
                    first.session(),
                    sessions.authorize(first.credential())
                            .orElseThrow()
            );

            assertTrue(sessions.revoke(first.credential()));

            assertTrue(
                    sessions.authorize(first.credential())
                            .isEmpty()
            );

            assertEquals(
                    second.session(),
                    sessions.authorize(second.credential())
                            .orElseThrow()
            );

            assertFalse(sessions.revoke(first.credential()));
        }
    }

    @Test
    void rejectsRuntimeWhenRevocationTriggerIsDisabled() {

        owner.execute("""
                ALTER TABLE demo_sessions
                DISABLE TRIGGER
                    trg_demo_session_irreversible_revocation
                """);

        try {

            var error = assertThrows(
                    IllegalStateException.class,
                    () -> {
                        try (var runtime = openRuntime()) {
                            // Startup must fail.
                        }
                    }
            );

            assertEquals(
                    "Demo revocation protection unavailable",
                    error.getMessage()
            );

        } finally {

            owner.execute("""
                    ALTER TABLE demo_sessions
                    ENABLE TRIGGER
                        trg_demo_session_irreversible_revocation
                    """);
        }
    }

    @Test
    void rejectsRuntimeWithExcessiveDatabasePermissions() {

        owner.execute("""
                GRANT DELETE ON demo_sessions TO wj_demo_app
                """);

        try {

            var error = assertThrows(
                    IllegalStateException.class,
                    () -> {
                        try (var runtime = openRuntime()) {
                            // Startup must fail.
                        }
                    }
            );

            assertEquals(
                    "Unexpected demo database permissions",
                    error.getMessage()
            );

        } finally {

            owner.execute("""
                    REVOKE DELETE ON demo_sessions
                    FROM wj_demo_app
                    """);
        }
    }

    @Test
    void rejectsMalformedCredentialsBeforeConnecting() {

        assertThrows(
                IllegalArgumentException.class,
                () -> DemoRuntime.open(null)
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> DemoRuntime.open("")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> DemoRuntime.open("invalid-password")
        );
    }

    @Test
    void rejectsRuntimeWithUnexpectedRoleConfiguration() {

        owner.execute("""
                ALTER ROLE wj_demo_app CONNECTION LIMIT 20
                """);

        try {

            var error = assertThrows(
                    IllegalStateException.class,
                    () -> {
                        try (var runtime = openRuntime()) {
                            // Startup must fail.
                        }
                    }
            );

            assertEquals(
                    "Unexpected demo runtime role privileges",
                    error.getMessage()
            );

        } finally {

            owner.execute("""
                    ALTER ROLE wj_demo_app CONNECTION LIMIT 10
                    """);
        }
    }

    @Test
    void closesDatabasePoolAndRejectsFurtherSessionAccess() {

        var runtime = openRuntime();

        runtime.close();

        assertFalse(runtime.isReady());

        assertThrows(
                IllegalStateException.class,
                runtime::sessions
        );

        assertDoesNotThrow(runtime::close);
    }

    @Test
    void rejectsIncorrectDatabasePassword() {

        assertThrows(
                RuntimeException.class,
                () -> {
                    try (var runtime =
                            DemoRuntime.openForDatabase(
                                    postgres.getJdbcUrl(),
                                    "b".repeat(64)
                            )) {

                        // Startup must fail.
                    }
                }
        );
    }
}

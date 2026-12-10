import com.wjlogistics.backend.identity.demo.application.DemoSessionService;
import com.wjlogistics.backend.identity.demo.infrastructure.JdbcDemoSessionStore;

import org.flywaydb.core.Flyway;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.Clock;

public final class PrepareDemoDatabase {

    private static final String URL =
            "jdbc:postgresql://demo-db:5432/wj_demo"
            + "?connectTimeout=5&socketTimeout=30";

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }

    private static void log(String message) {
        System.out.println("WJ: " + message);
    }

    private static void verifyIdentity(
            DriverManagerDataSource source,
            String expectedUser
    ) throws SQLException {

        try (var connection = source.getConnection();
             var statement = connection.createStatement();
             var row = statement.executeQuery(
                     "SELECT current_database(), current_user")) {

            require(row.next(), "Database identity unavailable");

            require(
                    "wj_demo".equals(row.getString(1)),
                    "Unexpected database"
            );

            require(
                    expectedUser.equals(row.getString(2)),
                    "Unexpected database role"
            );
        }
    }

    private static void migrate(DriverManagerDataSource source)
            throws SQLException {

        verifyIdentity(source, "wj_demo");

        var flyway = Flyway.configure()
                .dataSource(source)
                .locations("classpath:db/demo-migration")
                .defaultSchema("public")
                .schemas("public")
                .cleanDisabled(true)
                .load();

        var before = flyway.info().all();

        require(
                before.length == 2,
                "Unexpected demo migration inventory"
        );

        int alreadyApplied = 0;
        boolean pendingSeen = false;

        for (int index = 0; index < before.length; index++) {

            var migration = before[index];

            require(
                    migration.getVersion() != null
                            && Integer.toString(index + 1)
                                    .equals(
                                            migration.getVersion()
                                                    .getVersion()
                                    ),
                    "Unexpected demo migration version"
            );

            String state = migration.getState().name();

            if ("SUCCESS".equals(state)) {

                require(
                        !pendingSeen,
                        "Unexpected migration history order"
                );

                alreadyApplied++;

            } else {

                require(
                        "PENDING".equals(state),
                        "Unexpected demo migration state"
                );

                pendingSeen = true;
            }
        }

        var result = flyway.migrate();

        require(
                result.migrationsExecuted == 2 - alreadyApplied,
                "Unexpected migration count"
        );

        flyway.validate();

        var after = flyway.info().all();

        require(
                after.length == 2,
                "Unexpected final migration inventory"
        );

        for (int index = 0; index < after.length; index++) {

            var migration = after[index];

            require(
                    migration.getVersion() != null
                            && Integer.toString(index + 1)
                                    .equals(
                                            migration.getVersion()
                                                    .getVersion()
                                    )
                            && "SUCCESS".equals(
                                    migration.getState().name()
                            ),
                    "Unexpected final migration state"
            );
        }

        log("DEMO_MIGRATIONS_EXECUTED: "
                + result.migrationsExecuted);

        log("DEMO_MIGRATION_V1: VERIFIED");
        log("DEMO_MIGRATION_V2: VERIFIED");
        log("FLYWAY_VALIDATION: PASSED");
    }

    private static void denied(
            DriverManagerDataSource source,
            String name,
            String sql
    ) throws SQLException {

        try (var connection = source.getConnection()) {

            connection.setAutoCommit(false);

            boolean rejected = false;

            try (var statement = connection.createStatement()) {
                statement.execute(sql);

            } catch (SQLException exception) {

                if (!"42501".equals(exception.getSQLState())) {
                    throw exception;
                }

                rejected = true;

            } finally {
                connection.rollback();
            }

            require(rejected, "Unexpected permission: " + name);

            log("PERMISSION_DENIED: " + name);
        }
    }

    private static void verify(DriverManagerDataSource source)
            throws SQLException {

        verifyIdentity(source, "wj_demo_app");

        try (var connection = source.getConnection();
             var statement = connection.createStatement();
             var row = statement.executeQuery("""
                     SELECT NOT rolsuper
                        AND NOT rolcreatedb
                        AND NOT rolcreaterole
                        AND NOT rolreplication
                        AND NOT rolbypassrls
                     FROM pg_roles
                     WHERE rolname = current_user
                     """)) {

            require(
                    row.next() && row.getBoolean(1),
                    "Elevated privileges detected"
            );
        }

        log("RESTRICTED_DATABASE_ROLE: VERIFIED");

        denied(source, "CREATE_TABLE",
                "CREATE TABLE public.wj_demo_permission_probe (id INT)");

        denied(source, "DELETE_SESSION",
                "DELETE FROM demo_sessions WHERE false");

        denied(source, "TRUNCATE_SESSIONS",
                "TRUNCATE TABLE demo_sessions");

        denied(source, "UPDATE_CREDENTIAL_DIGEST",
                "UPDATE demo_sessions SET credential_digest = '' WHERE false");

        denied(source, "READ_FLYWAY_HISTORY",
                "SELECT * FROM flyway_schema_history LIMIT 0");

        var service = new DemoSessionService(
                new JdbcDemoSessionStore(source),
                Clock.systemUTC(),
                1
        );

        var first = service.issue().orElseThrow();

        log("FIRST_TEST_WORKSPACE: " + first.session().workspaceId());

        require(
                service.authorize(first.credential())
                        .orElseThrow().equals(first.session()),
                "Session authorization failed"
        );

        require(
                service.issue().isEmpty(),
                "Capacity enforcement failed"
        );

        log("SESSION_ISSUANCE: VERIFIED");
        log("SESSION_AUTHORIZATION: VERIFIED");
        log("CAPACITY_ENFORCEMENT: VERIFIED");

        require(
                service.revoke(first.credential()),
                "First session revocation failed"
        );

        require(
                service.authorize(first.credential()).isEmpty(),
                "Revoked session still authorized"
        );

        var second = service.issue().orElseThrow();

        log("SECOND_TEST_WORKSPACE: " + second.session().workspaceId());

        require(
                !first.session().workspaceId()
                        .equals(second.session().workspaceId()),
                "Workspace identity reused"
        );

        require(
                service.revoke(second.credential()),
                "Second session revocation failed"
        );

        require(
                service.authorize(second.credential()).isEmpty(),
                "Second revoked session still authorized"
        );

        log("CAPACITY_RELEASE: VERIFIED");
        log("SESSION_REVOCATION: VERIFIED");
        log("REAL_DEMO_PERSISTENCE: PASSED");
    }

    public static void main(String[] args) {

        try {
            require(args.length == 1, "Expected execution mode");

            boolean migration = switch (args[0]) {
                case "migrate" -> true;
                case "verify" -> false;
                default -> throw new IllegalArgumentException(
                        "Invalid execution mode"
                );
            };

            var reader = new BufferedReader(
                    new InputStreamReader(
                            System.in,
                            StandardCharsets.US_ASCII
                    )
            );

            String password = reader.readLine();

            require(
                    password != null
                            && password.matches("[a-f0-9]{64}"),
                    "Invalid credential input"
            );

            var source = new DriverManagerDataSource(
                    URL,
                    migration ? "wj_demo" : "wj_demo_app",
                    password
            );

            if (migration) {
                migrate(source);
            } else {
                verify(source);
            }

        } catch (Exception exception) {

            log("FAILED: " + exception.getClass().getSimpleName());

            Throwable cause = exception;

            while (cause != null) {

                if (cause instanceof SQLException sql) {
                    log("SQL_STATE: " + sql.getSQLState());
                    break;
                }

                cause = cause.getCause();
            }

            System.exit(1);
        }
    }
}

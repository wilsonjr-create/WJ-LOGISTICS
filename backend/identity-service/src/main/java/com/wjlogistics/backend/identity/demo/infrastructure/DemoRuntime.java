package com.wjlogistics.backend.identity.demo.infrastructure;

import com.wjlogistics.backend.identity.demo.application.DemoSessionService;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.SQLException;
import java.time.Clock;
import java.util.concurrent.ThreadFactory;

/**
 * Dedicated, explicitly constructed demonstration runtime.
 *
 * Never registered as a component of the private Identity Service.
 * Never executes database migrations or uses database owner credentials.
 */
public final class DemoRuntime implements AutoCloseable {

    private static final String DATABASE_URL =
            "jdbc:postgresql://demo-db:5432/wj_demo"
            + "?connectTimeout=5&socketTimeout=30";

    private static final String DATABASE_USER = "wj_demo_app";

    private static final int MAXIMUM_POOL_SIZE = 4;

    private final HikariDataSource dataSource;

    private final DemoSessionService sessions;

    private DemoRuntime(HikariDataSource dataSource) {

        this.dataSource = dataSource;

        this.sessions = new DemoSessionService(
                new JdbcDemoSessionStore(dataSource),
                Clock.systemUTC(),
                DemoSessionService.DEFAULT_CAPACITY
        );
    }

    // Pool workers belong to the runtime, not to an HTTP request.
    static ThreadFactory poolThreadFactory() {

        var delegate = Thread.ofPlatform()
                .name("WjDemoRuntimePool:worker-", 0)
                .daemon(true)
                .inheritInheritableThreadLocals(false)
                .factory();

        return task -> {

            var thread = delegate.newThread(task);

            thread.setContextClassLoader(
                    DemoRuntime.class.getClassLoader()
            );

            return thread;
        };
    }

    public static DemoRuntime open(String password) {

        return openForDatabase(DATABASE_URL, password);
    }

    // Package-private connection override for integration tests.
    static DemoRuntime openForDatabase(
            String jdbcUrl,
            String password
    ) {

        if (password == null
                || !password.matches("[a-f0-9]{64}")) {

            throw new IllegalArgumentException(
                    "Invalid demo database credential");
        }

        var config = new HikariConfig();

        config.setPoolName("WjDemoRuntimePool");
        config.setThreadFactory(poolThreadFactory());
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(DATABASE_USER);
        config.setPassword(password);

        config.setSchema("public");

        config.setMaximumPoolSize(MAXIMUM_POOL_SIZE);
        config.setMinimumIdle(0);

        config.setConnectionTimeout(5000);
        config.setValidationTimeout(2000);
        config.setInitializationFailTimeout(5000);

        config.setIdleTimeout(60000);
        config.setMaxLifetime(600000);

        var dataSource = new HikariDataSource(config);

        try {

            verifyDatabase(dataSource);

            return new DemoRuntime(dataSource);

        } catch (RuntimeException exception) {

            dataSource.close();

            throw exception;
        }
    }

    private static void verifyDatabase(
            HikariDataSource dataSource
    ) {

        var jdbc = new JdbcTemplate(dataSource);

        Boolean identityVerified = jdbc.queryForObject(
                """
                SELECT
                    current_database() = 'wj_demo'
                    AND current_user = 'wj_demo_app'
                    AND session_user = 'wj_demo_app'
                    AND EXISTS (
                        SELECT 1
                        FROM pg_catalog.pg_database
                        WHERE datname = current_database()
                          AND pg_get_userbyid(datdba) = 'wj_demo'
                    )
                """,
                Boolean.class
        );

        require(
                identityVerified,
                "Unexpected demo database identity"
        );

        Boolean roleVerified = jdbc.queryForObject(
                """
                SELECT
                    rolcanlogin
                    AND NOT rolsuper
                    AND NOT rolcreatedb
                    AND NOT rolcreaterole
                    AND NOT rolinherit
                    AND NOT rolreplication
                    AND NOT rolbypassrls
                    AND rolconnlimit = 10
                    AND NOT pg_has_role(
                        current_user, 'wj_demo', 'MEMBER'
                    )
                FROM pg_catalog.pg_roles
                WHERE rolname = current_user
                """,
                Boolean.class
        );

        require(
                roleVerified,
                "Unexpected demo runtime role privileges"
        );

        Boolean permissionsVerified = jdbc.queryForObject(
                """
                SELECT
                    has_schema_privilege(
                        current_user, 'public', 'USAGE'
                    )
                    AND NOT has_schema_privilege(
                        current_user, 'public', 'CREATE'
                    )
                    AND has_table_privilege(
                        current_user,
                        'public.demo_sessions', 'SELECT'
                    )
                    AND has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'workspace_id', 'INSERT'
                    )
                    AND has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'credential_digest', 'INSERT'
                    )
                    AND has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'created_at', 'INSERT'
                    )
                    AND has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'expires_at', 'INSERT'
                    )
                    AND has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'revoked_at', 'UPDATE'
                    )
                    AND NOT has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'revoked_at', 'INSERT'
                    )
                    AND NOT has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'workspace_id', 'UPDATE'
                    )
                    AND NOT has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'created_at', 'UPDATE'
                    )
                    AND NOT has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'expires_at', 'UPDATE'
                    )
                    AND NOT has_column_privilege(
                        current_user,
                        'public.demo_sessions',
                        'credential_digest', 'UPDATE'
                    )
                    AND NOT has_table_privilege(
                        current_user,
                        'public.demo_sessions', 'DELETE'
                    )
                    AND NOT has_table_privilege(
                        current_user,
                        'public.demo_sessions', 'TRUNCATE'
                    )
                    AND NOT has_table_privilege(
                        current_user,
                        'public.demo_sessions', 'TRIGGER'
                    )
                    AND has_table_privilege(
                        current_user,
                        'public.demo_admission_gate', 'SELECT'
                    )
                    AND has_column_privilege(
                        current_user,
                        'public.demo_admission_gate',
                        'id', 'UPDATE'
                    )
                    AND NOT has_table_privilege(
                        current_user,
                        'public.flyway_schema_history', 'SELECT'
                    )
                """,
                Boolean.class
        );

        require(
                permissionsVerified,
                "Unexpected demo database permissions"
        );

        Boolean revocationVerified = jdbc.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM pg_catalog.pg_trigger
                    WHERE tgname =
                        'trg_demo_session_irreversible_revocation'
                      AND tgrelid =
                        'public.demo_sessions'::regclass
                      AND tgfoid =
                        'public.enforce_demo_session_revocation()'
                            ::regprocedure
                      AND tgenabled = 'O'
                      AND NOT tgisinternal
                )
                """,
                Boolean.class
        );

        require(
                revocationVerified,
                "Demo revocation protection unavailable"
        );
    }

    private static void require(
            Boolean condition,
            String message
    ) {

        if (!Boolean.TRUE.equals(condition)) {
            throw new IllegalStateException(message);
        }
    }

    /**
     * Checks connectivity through the restricted runtime pool.
     * Does not create sessions, execute migrations or expose errors.
     */
    public boolean isReady() {

        if (dataSource.isClosed()) {
            return false;
        }

        try (var connection = dataSource.getConnection()) {

            return connection.isValid(2);

        } catch (SQLException exception) {

            return false;
        }
    }

    public DemoSessionService sessions() {

        if (dataSource.isClosed()) {

            throw new IllegalStateException(
                    "Demo runtime is closed");
        }

        return sessions;
    }

    @Override
    public void close() {

        dataSource.close();
    }
}

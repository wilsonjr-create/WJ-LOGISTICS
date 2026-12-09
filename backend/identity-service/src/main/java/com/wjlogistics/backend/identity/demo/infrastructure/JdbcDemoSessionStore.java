package com.wjlogistics.backend.identity.demo.infrastructure;

import com.wjlogistics.backend.identity.demo.application.DemoSessionStore;
import com.wjlogistics.backend.identity.demo.domain.DemoSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC adapter for a dedicated demo database.
 *
 * No component scanning registration: private identity persistence
 * must never be selected implicitly.
 */
public final class JdbcDemoSessionStore implements DemoSessionStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public JdbcDemoSessionStore(DataSource demoDataSource) {

        Objects.requireNonNull(
                demoDataSource, "Demo data source is required");

        this.jdbc = new JdbcTemplate(demoDataSource);

        this.transaction = new TransactionTemplate(
                new DataSourceTransactionManager(demoDataSource)
        );

        transaction.setPropagationBehavior(
                TransactionDefinition.PROPAGATION_REQUIRES_NEW
        );

        transaction.setIsolationLevel(
                TransactionDefinition.ISOLATION_READ_COMMITTED
        );
    }

    @Override
    public boolean reserve(
            DemoSession session,
            String credentialDigest,
            int maximumActiveSessions
    ) {

        Boolean reserved = transaction.execute(status -> {

            // Serialize capacity allocation across service instances.
            Integer gate = jdbc.queryForObject(
                    """
                    SELECT id
                    FROM demo_admission_gate
                    WHERE id = 1
                    FOR UPDATE
                    """,
                    Integer.class
            );

            if (!Integer.valueOf(1).equals(gate)) {
                throw new IllegalStateException(
                        "Demo admission gate is unavailable");
            }

            Long active = jdbc.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM demo_sessions
                    WHERE revoked_at IS NULL
                      AND expires_at > ?
                    """,
                    Long.class,
                    utc(session.createdAt())
            );

            if (active == null) {
                throw new IllegalStateException(
                        "Demo capacity could not be determined");
            }

            if (active >= maximumActiveSessions) {
                return false;
            }

            int inserted = jdbc.update(
                    """
                    INSERT INTO demo_sessions (
                        workspace_id,
                        credential_digest,
                        created_at,
                        expires_at
                    ) VALUES (?, ?, ?, ?)
                    """,
                    session.workspaceId(),
                    credentialDigest,
                    utc(session.createdAt()),
                    utc(session.expiresAt())
            );

            if (inserted != 1) {
                throw new IllegalStateException(
                        "Demo session reservation failed");
            }

            return true;
        });

        return Boolean.TRUE.equals(reserved);
    }

    @Override
    public Optional<DemoSession> findActive(
            String credentialDigest,
            Instant now
    ) {

        var sessions = jdbc.query(
                """
                SELECT workspace_id, created_at, expires_at
                FROM demo_sessions
                WHERE credential_digest = ?
                  AND revoked_at IS NULL
                  AND created_at <= ?
                  AND expires_at > ?
                """,
                (row, index) -> new DemoSession(
                        row.getObject("workspace_id", UUID.class),
                        row.getObject(
                                "created_at", OffsetDateTime.class
                        ).toInstant(),
                        row.getObject(
                                "expires_at", OffsetDateTime.class
                        ).toInstant()
                ),
                credentialDigest,
                utc(now),
                utc(now)
        );

        return sessions.stream().findFirst();
    }

    @Override
    public boolean revoke(
            String credentialDigest,
            Instant now
    ) {

        Boolean revoked = transaction.execute(status ->
                jdbc.update(
                        """
                        UPDATE demo_sessions
                        SET revoked_at = ?
                        WHERE credential_digest = ?
                          AND revoked_at IS NULL
                          AND created_at <= ?
                          AND expires_at > ?
                        """,
                        utc(now),
                        credentialDigest,
                        utc(now),
                        utc(now)
                ) == 1
        );

        return Boolean.TRUE.equals(revoked);
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}

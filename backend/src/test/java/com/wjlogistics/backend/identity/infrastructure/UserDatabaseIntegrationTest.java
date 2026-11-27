package com.wjlogistics.backend.identity.infrastructure;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@Transactional
class UserDatabaseIntegrationTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_identity_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final OffsetDateTime CREATED =
            OffsetDateTime.parse("2026-01-01T10:00:00Z");

    private static final OffsetDateTime UPDATED =
            CREATED.plusHours(1);

    private int insertUser(
            UUID id,
            String name,
            String email,
            String hash,
            String role,
            String status,
            OffsetDateTime created,
            OffsetDateTime updated,
            OffsetDateTime lastLogin
    ) {
        return jdbcTemplate.update(
                """
                INSERT INTO users (
                    id, full_name, email, password_hash,
                    role, status, created_at, updated_at,
                    last_login_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, name, email, hash, role, status,
                created, updated, lastLogin
        );
    }

    private void assertConstraint(
            String constraint,
            String name,
            String email,
            String hash,
            String role,
            String status,
            OffsetDateTime created,
            OffsetDateTime updated,
            OffsetDateTime lastLogin
    ) {
        var exception = assertThrows(
                DataIntegrityViolationException.class,
                () -> insertUser(
                        UUID.randomUUID(),
                        name, email, hash, role, status,
                        created, updated, lastLogin
                )
        );

        assertTrue(
                exception.getMostSpecificCause()
                        .getMessage()
                        .contains(constraint)
        );
    }

    @Test
    void shouldCreateUsersTable() {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'public'
                    AND table_name = 'users'
                )
                """,
                Boolean.class
        );

        assertEquals(Boolean.TRUE, exists);
    }

    @Test
    void shouldApplyFlywayV2Successfully() {

        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version = '2'
                AND success = true
                """,
                Integer.class
        );

        assertEquals(1, count);
    }

    @Test
    void shouldInsertValidUser() {

        UUID id = UUID.randomUUID();

        int inserted = insertUser(
                id, "John Smith", "john@example.com",
                "test-hash", "MANAGER", "ACTIVE",
                CREATED, UPDATED, null
        );

        assertEquals(1, inserted);

        assertEquals(
                "john@example.com",
                jdbcTemplate.queryForObject(
                        "SELECT email FROM users WHERE id = ?",
                        String.class, id
                )
        );

        assertEquals(
                "ACTIVE",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM users WHERE id = ?",
                        String.class, id
                )
        );
    }

    @Test
    void shouldRejectDuplicateEmail() {

        assertEquals(1, insertUser(
                UUID.randomUUID(),
                "John Smith", "duplicate@example.com",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, UPDATED, null
        ));

        var exception = assertThrows(
                DuplicateKeyException.class,
                () -> insertUser(
                        UUID.randomUUID(),
                        "Jane Smith", "duplicate@example.com",
                        "test-hash", "MANAGER", "ACTIVE",
                        CREATED, UPDATED, null
                )
        );

        assertTrue(
                exception.getMostSpecificCause()
                        .getMessage()
                        .contains("uk_users_email")
        );
    }

    @Test
    void shouldRejectInvalidEmail() {

        assertConstraint(
                "chk_users_email",
                "John Smith", "invalid-email",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, UPDATED, null
        );
    }

    @Test
    void shouldRejectNonNormalizedEmail() {

        assertConstraint(
                "chk_users_email",
                "John Smith", "JOHN@EXAMPLE.COM",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, UPDATED, null
        );
    }

    @Test
    void shouldRejectEmptyFullName() {

        assertConstraint(
                "chk_users_full_name",
                "   ", "john@example.com",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, UPDATED, null
        );
    }

    @Test
    void shouldRejectEmptyPasswordHash() {

        assertConstraint(
                "chk_users_password_hash",
                "John Smith", "john@example.com",
                "", "VIEWER", "ACTIVE",
                CREATED, UPDATED, null
        );
    }

    @Test
    void shouldRejectInvalidRole() {

        assertConstraint(
                "chk_users_role",
                "John Smith", "john@example.com",
                "test-hash", "SUPERUSER", "ACTIVE",
                CREATED, UPDATED, null
        );
    }

    @Test
    void shouldRejectInvalidStatus() {

        assertConstraint(
                "chk_users_status",
                "John Smith", "john@example.com",
                "test-hash", "VIEWER", "UNKNOWN",
                CREATED, UPDATED, null
        );
    }

    @Test
    void shouldRejectUpdateBeforeCreation() {

        assertConstraint(
                "chk_users_timestamps",
                "John Smith", "john@example.com",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, CREATED.minusHours(1), null
        );
    }

    @Test
    void shouldRejectLoginBeforeCreation() {

        assertConstraint(
                "chk_users_last_login",
                "John Smith", "john@example.com",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, UPDATED, CREATED.minusHours(1)
        );
    }

    @Test
    void shouldRejectLoginAfterUpdate() {

        assertConstraint(
                "chk_users_last_login",
                "John Smith", "john@example.com",
                "test-hash", "VIEWER", "ACTIVE",
                CREATED, UPDATED, UPDATED.plusHours(1)
        );
    }

    @Test
    void shouldAcceptValidLastLogin() {

        UUID id = UUID.randomUUID();

        assertEquals(1, insertUser(
                id, "John Smith", "john@example.com",
                "test-hash", "DRIVER", "ACTIVE",
                CREATED, UPDATED, UPDATED
        ));

        OffsetDateTime lastLogin = jdbcTemplate.queryForObject(
                "SELECT last_login_at FROM users WHERE id = ?",
                OffsetDateTime.class,
                id
        );

        assertNotNull(lastLogin);
        assertEquals(UPDATED.toInstant(), lastLogin.toInstant());
    }
}

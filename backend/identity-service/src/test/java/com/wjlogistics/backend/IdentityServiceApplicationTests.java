package com.wjlogistics.backend;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
class IdentityServiceApplicationTests
        extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "users",
            "refresh_token_families",
            "refresh_tokens"
    })
    void shouldCreateIdentityOwnedTables(String table) {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'public'
                    AND table_name = ?
                )
                """,
                Boolean.class,
                table
        );

        assertEquals(Boolean.TRUE, exists);
    }

    @Test
    void shouldNotCreateOperationsTables() {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM information_schema.tables
                    WHERE table_schema = 'public'
                    AND table_name = 'vehicles'
                )
                """,
                Boolean.class
        );

        assertEquals(Boolean.FALSE, exists);
    }

    @Test
    void shouldApplyOnlyIdentityMigrations() {

        var versions = jdbcTemplate.queryForList(
                """
                SELECT version
                FROM flyway_schema_history
                WHERE success = true
                AND version IS NOT NULL
                ORDER BY installed_rank
                """,
                String.class
        );

        assertEquals(
                java.util.List.of("2", "3", "4"),
                versions
        );
    }

    @Test
    void shouldPreserveSecurityStateTriggers() {

        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM information_schema.triggers
                WHERE trigger_schema = 'public'
                AND trigger_name IN (
                    'trg_protect_refresh_token_consumption',
                    'trg_protect_refresh_token_family_revocation'
                )
                """,
                Integer.class
        );

        assertEquals(2, count);
    }
}

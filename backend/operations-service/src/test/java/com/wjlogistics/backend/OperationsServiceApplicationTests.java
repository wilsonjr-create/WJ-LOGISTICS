package com.wjlogistics.backend;

import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class OperationsServiceApplicationTests extends OperationsJwtTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextLoads() {
    }

    @Test
    void shouldCreateOperationsOwnedTable() {

        assertTrue(tableExists("vehicles"));
        assertTrue(tableExists("drivers"));
        assertTrue(tableExists("customers"));
        assertTrue(tableExists("cargo_orders"));
        assertTrue(tableExists("dispatches"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "users",
            "refresh_tokens",
            "refresh_token_families"
    })
    void shouldNotCreateIdentityTables(String table) {

        assertFalse(tableExists(table));
    }

    @Test
    void shouldApplyOnlyOperationsMigrations() {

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
                java.util.List.of("1", "2", "3", "4"),
                versions
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/vehicles",
            "/api/v1/vehicles/count",
            "/api/v1/auth/login",
            "/actuator/health"
    })
    void shouldRejectAnonymousRequests(
            String path
    ) throws Exception {

        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized());
    }

    private boolean tableExists(String table) {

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

        return Boolean.TRUE.equals(exists);
    }
}

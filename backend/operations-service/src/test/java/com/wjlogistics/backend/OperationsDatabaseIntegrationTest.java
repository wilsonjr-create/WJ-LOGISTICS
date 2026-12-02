package com.wjlogistics.backend;

import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;


import org.junit.jupiter.api.Test;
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
class OperationsDatabaseIntegrationTest extends OperationsJwtTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_operations_constraints_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void shouldCreateVehiclesTable() {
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

        assertEquals(Boolean.TRUE, exists);
    }

    @Test
    void shouldApplyFlywayMigrationSuccessfully() {
        Integer count = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version = '1'
                AND success = true
                """,
                Integer.class
        );

        assertEquals(1, count);
    }


    @Test
    @org.springframework.transaction.annotation.Transactional
    void shouldInsertValidVehicle() {

        java.util.UUID id = java.util.UUID.randomUUID();

        int inserted = jdbcTemplate.update(
                """
                INSERT INTO vehicles (
                    id,
                    license_plate,
                    manufacturer,
                    model,
                    manufacturing_year,
                    type,
                    load_capacity_kg,
                    mileage,
                    status,
                    created_at,
                    updated_at
                ) VALUES (
                    ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
                """,
                id,
                "WJL1A23",
                "Volvo",
                "FH 540",
                2024,
                "TRUCK",
                new java.math.BigDecimal("25000"),
                15000L,
                "AVAILABLE"
        );

        assertEquals(1, inserted);

        String plate = jdbcTemplate.queryForObject(
                "SELECT license_plate FROM vehicles WHERE id = ?",
                String.class,
                id
        );

        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM vehicles WHERE id = ?",
                String.class,
                id
        );

        assertEquals("WJL1A23", plate);
        assertEquals("AVAILABLE", status);
    }



    @Test
    @org.springframework.transaction.annotation.Transactional
    void shouldRejectDuplicateLicensePlate() {

        String sql = """
                INSERT INTO vehicles (
                    id,
                    license_plate,
                    manufacturer,
                    model,
                    manufacturing_year,
                    type,
                    load_capacity_kg,
                    mileage,
                    status,
                    created_at,
                    updated_at
                ) VALUES (
                    ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
                """;

        int inserted = jdbcTemplate.update(
                sql,
                java.util.UUID.randomUUID(),
                "DUP1A23",
                "Volvo",
                "FH 540",
                2024,
                "TRUCK",
                new java.math.BigDecimal("25000"),
                15000L,
                "AVAILABLE"
        );

        assertEquals(1, inserted);

        var exception = assertThrows(
                org.springframework.dao.DuplicateKeyException.class,
                () -> jdbcTemplate.update(
                        sql,
                        java.util.UUID.randomUUID(),
                        "DUP1A23",
                        "Scania",
                        "R 450",
                        2025,
                        "TRUCK",
                        new java.math.BigDecimal("28000"),
                        5000L,
                        "AVAILABLE"
                )
        );

        assertTrue(
                exception.getMostSpecificCause()
                        .getMessage()
                        .contains("uk_vehicles_license_plate")
        );
    }



    @Test
    @org.springframework.transaction.annotation.Transactional
    void shouldRejectNegativeMileage() {

        var exception = assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        INSERT INTO vehicles (
                            id,
                            license_plate,
                            manufacturer,
                            model,
                            manufacturing_year,
                            type,
                            load_capacity_kg,
                            mileage,
                            status,
                            created_at,
                            updated_at
                        ) VALUES (
                            ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            CURRENT_TIMESTAMP,
                            CURRENT_TIMESTAMP
                        )
                        """,
                        java.util.UUID.randomUUID(),
                        "NEG1A23",
                        "Volvo",
                        "FH 540",
                        2024,
                        "TRUCK",
                        new java.math.BigDecimal("25000"),
                        -100L,
                        "AVAILABLE"
                )
        );

        assertTrue(
                exception.getMostSpecificCause()
                        .getMessage()
                        .contains("chk_vehicles_mileage")
        );
    }



    @Test
    @org.springframework.transaction.annotation.Transactional
    void shouldRejectNegativeLoadCapacity() {

        var exception = assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        INSERT INTO vehicles (
                            id,
                            license_plate,
                            manufacturer,
                            model,
                            manufacturing_year,
                            type,
                            load_capacity_kg,
                            mileage,
                            status,
                            created_at,
                            updated_at
                        ) VALUES (
                            ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            CURRENT_TIMESTAMP,
                            CURRENT_TIMESTAMP
                        )
                        """,
                        java.util.UUID.randomUUID(),
                        "CAP1A23",
                        "Volvo",
                        "FH 540",
                        2024,
                        "TRUCK",
                        new java.math.BigDecimal("-500"),
                        15000L,
                        "AVAILABLE"
                )
        );

        assertTrue(
                exception.getMostSpecificCause()
                        .getMessage()
                        .contains("chk_vehicles_load_capacity")
        );
    }



    @Test
    @org.springframework.transaction.annotation.Transactional
    void shouldRejectInvalidVehicleType() {
        assertInvalidVehicleClassification(
                "AIRPLANE",
                "AVAILABLE",
                "chk_vehicles_type"
        );
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void shouldRejectInvalidVehicleStatus() {
        assertInvalidVehicleClassification(
                "TRUCK",
                "UNKNOWN",
                "chk_vehicles_status"
        );
    }

    private void assertInvalidVehicleClassification(
            String type,
            String status,
            String constraint
    ) {

        var exception = assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.update(
                        """
                        INSERT INTO vehicles (
                            id,
                            license_plate,
                            manufacturer,
                            model,
                            manufacturing_year,
                            type,
                            load_capacity_kg,
                            mileage,
                            status,
                            created_at,
                            updated_at
                        ) VALUES (
                            ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            CURRENT_TIMESTAMP,
                            CURRENT_TIMESTAMP
                        )
                        """,
                        java.util.UUID.randomUUID(),
                        "INV1A23",
                        "Volvo",
                        "FH 540",
                        2024,
                        type,
                        new java.math.BigDecimal("25000"),
                        15000L,
                        status
                )
        );

        assertTrue(
                exception.getMostSpecificCause()
                        .getMessage()
                        .contains(constraint)
        );
    }

}

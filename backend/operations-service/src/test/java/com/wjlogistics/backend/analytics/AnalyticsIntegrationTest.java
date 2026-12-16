package com.wjlogistics.backend.analytics;

import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class AnalyticsIntegrationTest extends OperationsJwtTestSupport {

    private static final String PATH = "/api/v1/analytics/operations";
    private static final ZoneId ZONE = ZoneId.of("Europe/Madrid");

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Autowired
    AnalyticsService service;

    private String bearer(String role) throws Exception {
        return "Bearer " + token(role);
    }

    private String code(UUID id) {
        return id.toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private UUID vehicle(String status) {

        UUID id = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO vehicles (
                    id, license_plate, manufacturer, model,
                    manufacturing_year, type, load_capacity_kg,
                    mileage, status, created_at, updated_at
                ) VALUES (?, ?, 'Volvo', 'FH16', 2025,
                    'TRUCK', 24000, 15100, ?,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, id, "TRK-" + code(id), status);

        return id;
    }

    private UUID driver(String status, LocalDate expiry) {

        UUID id = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO drivers (
                    id, employee_code, full_name,
                    license_category, license_expires_on, status
                ) VALUES (?, ?, 'Test Driver', 'CE', ?, ?)
                """, id, "DRV-" + code(id), expiry, status);

        return id;
    }

    private UUID customer() {

        UUID id = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO customers (
                    id, customer_code, company_name, city, country_code
                ) VALUES (?, ?, 'Test Customer', 'Zaragoza', 'ES')
                """, id, "CUS-" + code(id));

        return id;
    }

    private Timestamp timestamp(Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private void dispatch(
            UUID customer,
            UUID vehicle,
            UUID driver,
            String status,
            long weight,
            LocalDate day,
            long hours
    ) {

        UUID cargo = UUID.randomUUID();
        UUID dispatch = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO cargo_orders (
                    id, reference, customer_id, description, weight_kg,
                    origin_city, origin_country,
                    destination_city, destination_country, status
                ) VALUES (?, ?, ?, 'Equipment', ?,
                    'Zaragoza', 'ES', 'Lyon', 'FR', ?)
                """,
                cargo, "CRG-" + code(cargo), customer, weight,
                status.equals("COMPLETED") ? "DELIVERED" : "READY");

        Instant created = day.atTime(8, 0).atZone(ZONE).toInstant();
        Instant started = null;
        Instant ended = null;

        if (status.equals("IN_TRANSIT") || status.equals("COMPLETED")) {
            started = created.plusSeconds(3600);

            if (status.equals("COMPLETED")) {
                ended = started.plusSeconds(hours * 3600);
            }
        }

        if (status.equals("CANCELLED")) {
            ended = created.plusSeconds(60);
        }

        jdbc.update("""
                INSERT INTO dispatches (
                    id, reference, cargo_id, vehicle_id, driver_id,
                    status, created_at, started_at, ended_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                dispatch, "DSP-" + code(dispatch), cargo, vehicle, driver,
                status, timestamp(created), timestamp(started), timestamp(ended));
    }

    @Test
    void returnsEmptySnapshotWithoutFabricatingMetrics() {

        var result = service.snapshot();

        assertEquals(0L, result.fleet().total());
        assertEquals(0L, result.drivers().total());
        assertEquals(0L, result.deliveries().completed());
        assertNull(result.deliveries().averageDurationSeconds());

        assertEquals(0, BigDecimal.ZERO.compareTo(
                result.fleet().utilizationPercent()));

        assertEquals(30, result.daily().size());
        assertEquals(result.toDate().minusDays(29), result.fromDate());

        assertTrue(result.daily().stream().allMatch(day ->
                day.completed() == 0
                && day.weightKg().signum() == 0));
    }

    @Test
    void calculatesActualMetricsAndExcludesHistoricalDeliveries() {

        LocalDate today = service.snapshot().toDate();

        UUID customer = customer();

        UUID plannedVehicle = vehicle("AVAILABLE");
        UUID transitVehicle = vehicle("IN_TRANSIT");
        UUID freeVehicle = vehicle("AVAILABLE");

        vehicle("INACTIVE");
        vehicle("IN_MAINTENANCE");
        vehicle("IN_TRANSIT");

        UUID plannedDriver = driver("AVAILABLE", today.plusYears(2));
        UUID transitDriver = driver("UNAVAILABLE", today.plusYears(2));
        UUID freeDriver = driver("AVAILABLE", today.plusYears(2));

        driver("AVAILABLE", today.minusDays(1));

        dispatch(customer, plannedVehicle, plannedDriver,
                "PLANNED", 1000, today.minusDays(1), 0);

        dispatch(customer, transitVehicle, transitDriver,
                "IN_TRANSIT", 2000, today.minusDays(1), 0);

        dispatch(customer, freeVehicle, freeDriver,
                "COMPLETED", 1500, today.minusDays(29), 2);

        dispatch(customer, freeVehicle, freeDriver,
                "COMPLETED", 2500, today.minusDays(1), 4);

        dispatch(customer, freeVehicle, freeDriver,
                "COMPLETED", 9000, today.minusDays(30), 6);

        dispatch(customer, freeVehicle, freeDriver,
                "CANCELLED", 500, today.minusDays(1), 0);

        var result = service.snapshot();

        assertEquals(6L, result.fleet().total());
        assertEquals(5L, result.fleet().nonInactive());
        assertEquals(1L, result.fleet().available());
        assertEquals(3L, result.fleet().allocated());

        assertEquals(0, new BigDecimal("60").compareTo(
                result.fleet().utilizationPercent()));

        assertEquals(4L, result.drivers().total());
        assertEquals(1L, result.drivers().available());
        assertEquals(2L, result.drivers().reserved());

        assertEquals(1L, result.dispatches().planned());
        assertEquals(1L, result.dispatches().inTransit());
        assertEquals(3L, result.dispatches().completed());
        assertEquals(1L, result.dispatches().cancelled());

        assertEquals(2L, result.deliveries().completed());

        assertEquals(0, new BigDecimal("4000").compareTo(
                result.deliveries().weightKg()));

        assertEquals(0, new BigDecimal("10800").compareTo(
                result.deliveries().averageDurationSeconds()));

        assertEquals(1L, result.daily().get(0).completed());
        assertEquals(0L, result.daily().get(1).completed());
        assertEquals(1L, result.daily().get(28).completed());

        assertEquals(2L, result.daily().stream()
                .mapToLong(delivery -> Objects.requireNonNull(delivery).completed())
                .sum());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "MANAGER", "DISPATCHER", "VIEWER"})
    void allowsOperationalReadRoles(String role) throws Exception {

        mvc.perform(get(PATH)
                        .header("Authorization", bearer(role)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.timeZone").value("Europe/Madrid"))
                .andExpect(jsonPath("$.fleet.total").value(0))
                .andExpect(jsonPath("$.daily.length()").value(30));
    }

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get(PATH))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsDriverAccess() throws Exception {
        mvc.perform(get(PATH)
                        .header("Authorization", bearer("DRIVER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsMutationRequests() throws Exception {
        mvc.perform(post(PATH)
                        .header("Authorization", bearer("ADMIN")))
                .andExpect(status().isForbidden());
    }
}

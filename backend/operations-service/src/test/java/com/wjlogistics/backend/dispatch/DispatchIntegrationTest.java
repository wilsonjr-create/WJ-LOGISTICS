package com.wjlogistics.backend.dispatch;

import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class DispatchIntegrationTest extends OperationsJwtTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DispatchService dispatchService;

    private record Resources(
            UUID customer, UUID cargo, UUID vehicle, UUID driver
    ) {}

    private String bearer(String role) throws Exception {
        return "Bearer " + token(role);
    }

    private Resources seed() {

        UUID customer = UUID.randomUUID();
        UUID cargo = UUID.randomUUID();
        UUID vehicle = UUID.randomUUID();
        UUID driver = UUID.randomUUID();

        String suffix = customer.toString().substring(0, 8).toUpperCase();

        jdbc.update("""
                INSERT INTO customers (
                    id, customer_code, company_name, city, country_code
                ) VALUES (?, ?, 'Test Customer', 'Zaragoza', 'ES')
                """, customer, "CUS-" + suffix);

        jdbc.update("""
                INSERT INTO cargo_orders (
                    id, reference, customer_id, description, weight_kg,
                    origin_city, origin_country,
                    destination_city, destination_country, status
                ) VALUES (?, ?, ?, 'Equipment', 1500,
                    'Zaragoza', 'ES', 'Lyon', 'FR', 'READY')
                """, cargo, "CRG-" + suffix, customer);

        jdbc.update("""
                INSERT INTO vehicles (
                    id, license_plate, manufacturer, model,
                    manufacturing_year, type, load_capacity_kg,
                    mileage, status, created_at, updated_at
                ) VALUES (?, ?, 'Volvo', 'FH16', 2025,
                    'TRUCK', 24000, 15100, 'AVAILABLE',
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, vehicle, "TRK-" + suffix);

        jdbc.update("""
                INSERT INTO drivers (
                    id, employee_code, full_name,
                    license_category, license_expires_on
                ) VALUES (?, ?, 'Test Driver', 'CE', ?)
                """, driver, "DRV-" + suffix, LocalDate.now().plusYears(5));

        return new Resources(customer, cargo, vehicle, driver);
    }

    private String body(String reference, Resources r) {
        return """
                {
                    "reference":"%s",
                    "cargoId":"%s",
                    "vehicleId":"%s",
                    "driverId":"%s"
                }
                """.formatted(reference, r.cargo(), r.vehicle(), r.driver());
    }

    private String plan(Resources r, String reference) throws Exception {
        return mvc.perform(post("/api/v1/dispatches")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(reference, r)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PLANNED"))
                .andReturn().getResponse().getHeader("Location");
    }

    private void assertResourceStatus(
            String table, UUID id, String expected
    ) {
        assertEquals(expected, jdbc.queryForObject(
                "SELECT status FROM " + table + " WHERE id = ?",
                String.class, id));
    }

    @Test
    void completesFullDispatchLifecycle() throws Exception {

        Resources r = seed();
        String path = plan(r, "DSP-001");

        mvc.perform(get(path)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value("DSP-001"));

        mvc.perform(get("/api/v1/dispatches")
                        .header("Authorization", bearer("VIEWER")))
                .andExpect(status().isOk());

        mvc.perform(patch(path + "/start")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_TRANSIT"));

        assertResourceStatus("vehicles", r.vehicle(), "IN_TRANSIT");
        assertResourceStatus("drivers", r.driver(), "UNAVAILABLE");

        mvc.perform(patch(path + "/complete")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mileage\":16400}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        assertResourceStatus("vehicles", r.vehicle(), "AVAILABLE");
        assertResourceStatus("drivers", r.driver(), "AVAILABLE");
        assertResourceStatus("cargo_orders", r.cargo(), "DELIVERED");

        assertEquals(16400L, jdbc.queryForObject(
                "SELECT mileage FROM vehicles WHERE id = ?",
                Long.class, r.vehicle()));

        mvc.perform(patch("/api/v1/cargo/" + r.cargo() + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void cancelsAndReleasesPlannedResources() throws Exception {

        Resources r = seed();
        String path = plan(r, "DSP-001");

        mvc.perform(patch(path + "/cancel")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        plan(r, "DSP-002");
    }

    @Test
    void preventsManualChangesToReservedResources() throws Exception {

        Resources r = seed();
        plan(r, "DSP-001");

        mvc.perform(patch("/api/v1/vehicles/" + r.vehicle() + "/start-trip")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isConflict());

        mvc.perform(patch("/api/v1/drivers/" + r.driver() + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isConflict());

        mvc.perform(patch("/api/v1/cargo/" + r.cargo() + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void preventsDuplicateVehicleDriverAndCargoAssignments() throws Exception {

        Resources first = seed();
        Resources second = seed();

        plan(first, "DSP-001");

        var conflicts = new Resources[]{
                new Resources(second.customer(), second.cargo(),
                        first.vehicle(), second.driver()),

                new Resources(second.customer(), second.cargo(),
                        second.vehicle(), first.driver()),

                new Resources(first.customer(), first.cargo(),
                        second.vehicle(), second.driver())
        };

        for (Resources conflict : conflicts) {
            mvc.perform(post("/api/v1/dispatches")
                            .header("Authorization", bearer("MANAGER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("DSP-002", conflict)))
                    .andExpect(status().isConflict());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "capacity", "expiry", "category",
            "vehicle", "driver", "customer", "cargo"
    })
    void rejectsIneligibleResources(String reason) throws Exception {

        Resources r = seed();

        switch (reason) {
            case "capacity" -> jdbc.update(
                    "UPDATE vehicles SET load_capacity_kg = 100 WHERE id = ?",
                    r.vehicle());
            case "expiry" -> jdbc.update(
                    "UPDATE drivers SET license_expires_on = ? WHERE id = ?",
                    LocalDate.now().minusDays(2), r.driver());
            case "category" -> jdbc.update(
                    "UPDATE drivers SET license_category = 'B' WHERE id = ?",
                    r.driver());
            case "vehicle" -> jdbc.update(
                    "UPDATE vehicles SET status = 'IN_MAINTENANCE' WHERE id = ?",
                    r.vehicle());
            case "driver" -> jdbc.update(
                    "UPDATE drivers SET status = 'UNAVAILABLE' WHERE id = ?",
                    r.driver());
            case "customer" -> jdbc.update(
                    "UPDATE customers SET status = 'INACTIVE' WHERE id = ?",
                    r.customer());
            case "cargo" -> jdbc.update(
                    "UPDATE cargo_orders SET status = 'PENDING' WHERE id = ?",
                    r.cargo());
            default -> fail("Unknown test scenario");
        }

        mvc.perform(post("/api/v1/dispatches")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("DSP-001", r)))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectsInvalidTransitionsAndDecreasingMileage() throws Exception {

        Resources r = seed();
        String path = plan(r, "DSP-001");

        mvc.perform(patch(path + "/complete")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mileage\":16400}"))
                .andExpect(status().isConflict());

        mvc.perform(patch(path + "/start")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk());

        mvc.perform(patch(path + "/cancel")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isConflict());

        mvc.perform(patch(path + "/complete")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mileage\":100}"))
                .andExpect(status().isConflict());

        assertResourceStatus("vehicles", r.vehicle(), "IN_TRANSIT");
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRIVER", "DISPATCHER", "VIEWER"})
    void rejectsUnauthorizedMutations(String role) throws Exception {

        Resources r = seed();

        mvc.perform(post("/api/v1/dispatches")
                        .header("Authorization", bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("DSP-001", r)))
                .andExpect(status().isForbidden());

        for (String action : new String[]{"start", "complete", "cancel"}) {
            mvc.perform(patch("/api/v1/dispatches/"
                            + UUID.randomUUID() + "/" + action)
                            .header("Authorization", bearer(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"mileage\":16000}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/v1/dispatches"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsDirectDeliveryConfirmation() throws Exception {

        Resources r = seed();

        mvc.perform(patch("/api/v1/cargo/" + r.cargo() + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"vehicle", "driver", "cargo"})
    @Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED
    )
    void preventsConcurrentReservations(String sharedResource) throws Exception {

        Resources a = seed();
        Resources b = seed();

        Resources competing = switch (sharedResource) {
            case "vehicle" -> new Resources(
                    b.customer(), b.cargo(), a.vehicle(), b.driver());
            case "driver" -> new Resources(
                    b.customer(), b.cargo(), b.vehicle(), a.driver());
            case "cargo" -> new Resources(
                    a.customer(), a.cargo(), b.vehicle(), b.driver());
            default -> throw new IllegalArgumentException(sharedResource);
        };

        var ready = new java.util.concurrent.CountDownLatch(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var unit = java.util.concurrent.TimeUnit.SECONDS;
        String reference = "RACE-" + a.customer().toString().substring(0, 8);

        java.util.function.Function<
                DispatchRegistration, java.util.concurrent.Callable<Integer>
        > attempt = request -> () -> {
            ready.countDown();

            if (!start.await(10, unit)) {
                throw new IllegalStateException("Concurrent start timed out.");
            }

            try {
                dispatchService.plan(request);
                return 201;
            } catch (org.springframework.web.server.ResponseStatusException failure) {
                return failure.getStatusCode().value();
            }
        };

        try {
            var first = pool.submit(attempt.apply(new DispatchRegistration(
                    reference + "-A", a.cargo(), a.vehicle(), a.driver())));

            var second = pool.submit(attempt.apply(new DispatchRegistration(
                    reference + "-B", competing.cargo(),
                    competing.vehicle(), competing.driver())));

            assertTrue(ready.await(10, unit));
            start.countDown();

            var outcomes = java.util.stream.Stream.of(
                    first.get(20, unit), second.get(20, unit))
                    .sorted().toList();

            assertEquals(java.util.List.of(201, 409), outcomes);

            assertEquals(1L, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM dispatches
                    WHERE cargo_id IN (?, ?)
                    """, Long.class, a.cargo(), b.cargo()));

        } finally {
            start.countDown();
            pool.shutdownNow();

            assertTrue(pool.awaitTermination(30, unit));

            jdbc.update("DELETE FROM dispatches WHERE cargo_id IN (?, ?)",
                    a.cargo(), b.cargo());
            jdbc.update("DELETE FROM cargo_orders WHERE id IN (?, ?)",
                    a.cargo(), b.cargo());
            jdbc.update("DELETE FROM vehicles WHERE id IN (?, ?)",
                    a.vehicle(), b.vehicle());
            jdbc.update("DELETE FROM drivers WHERE id IN (?, ?)",
                    a.driver(), b.driver());
            jdbc.update("DELETE FROM customers WHERE id IN (?, ?)",
                    a.customer(), b.customer());
        }
    }
}

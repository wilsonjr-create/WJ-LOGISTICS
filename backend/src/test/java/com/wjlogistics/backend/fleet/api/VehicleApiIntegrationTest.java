package com.wjlogistics.backend.fleet.api;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.shared.security.jwt.JwtTokenService;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;


import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.wjlogistics.backend.fleet.application.VehicleService;
import com.wjlogistics.backend.fleet.application.dto.CreateVehicleRequest;
import com.wjlogistics.backend.fleet.application.dto.VehicleResponse;
import com.wjlogistics.backend.fleet.domain.VehicleType;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(VehicleApiIntegrationTest.FleetTestSecurityConfiguration.class)
@Testcontainers
@Transactional
class VehicleApiIntegrationTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_api_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VehicleService service;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String registrationJson(String plate) {
        return """
                {
                    "licensePlate": "%s",
                    "manufacturer": "Volvo",
                    "model": "FH 540",
                    "manufacturingYear": 2024,
                    "type": "TRUCK",
                    "loadCapacityKg": 25000,
                    "mileage": 10000
                }
                """.formatted(plate);
    }

    private VehicleResponse createVehicle(String plate) {

        return service.create(new CreateVehicleRequest(
                plate,
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000L
        ));
    }

    @Test
    void shouldRegisterAndPersistVehicle() throws Exception {

        performAuthenticated(post("/api/v1/vehicles")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registrationJson("API1A23")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.licensePlate")
                        .value("API1A23"))
                .andExpect(jsonPath("$.status")
                        .value("AVAILABLE"));

        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM vehicles WHERE license_plate = ?",
                Long.class,
                "API1A23"
        );

        assertEquals(1L, count);
    }

    @Test
    void shouldRetrievePersistedVehicle() throws Exception {

        VehicleResponse vehicle = createVehicle("API2B34");

        performAuthenticated(get(
                        "/api/v1/vehicles/{id}",
                        vehicle.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id")
                        .value(vehicle.id().toString()))
                .andExpect(jsonPath("$.licensePlate")
                        .value("API2B34"));
    }

    @Test
    void shouldListPersistedVehicles() throws Exception {

        createVehicle("API3C45");
        createVehicle("API4D56");

        performAuthenticated(get("/api/v1/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void shouldCountPersistedVehicles() throws Exception {

        createVehicle("API5E67");
        createVehicle("API6F78");

        performAuthenticated(get("/api/v1/vehicles/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));
    }

    @Test
    void shouldReturnNotFoundForUnknownVehicle() throws Exception {

        performAuthenticated(get(
                        "/api/v1/vehicles/{id}",
                        UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("VEHICLE_NOT_FOUND"));
    }

    private String persistedStatus(UUID id) {
        return jdbcTemplate.queryForObject(
                "SELECT status FROM vehicles WHERE id = ?",
                String.class,
                id
        );
    }

    private Long persistedMileage(UUID id) {
        return jdbcTemplate.queryForObject(
                "SELECT mileage FROM vehicles WHERE id = ?",
                Long.class,
                id
        );
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPersistMileageUpdate() throws Exception {

        VehicleResponse vehicle = createVehicle("INT1A23");

        try {
            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/mileage",
                            vehicle.id())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"mileage": 15000}
                        """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.mileage").value(15000));

            assertEquals(15000L, persistedMileage(vehicle.id()));

        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE id = ?",
                    vehicle.id());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPersistTripLifecycle() throws Exception {

        VehicleResponse vehicle = createVehicle("INT2B34");

        try {
            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/start-trip",
                            vehicle.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status")
                            .value("IN_TRANSIT"));

            assertEquals("IN_TRANSIT", persistedStatus(vehicle.id()));

            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/finish-trip",
                            vehicle.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status")
                            .value("AVAILABLE"));

            assertEquals("AVAILABLE", persistedStatus(vehicle.id()));

        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE id = ?",
                    vehicle.id());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPersistMaintenanceLifecycle() throws Exception {

        VehicleResponse vehicle = createVehicle("INT3C45");

        try {
            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/start-maintenance",
                            vehicle.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status")
                            .value("IN_MAINTENANCE"));

            assertEquals(
                    "IN_MAINTENANCE",
                    persistedStatus(vehicle.id()));

            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/finish-maintenance",
                            vehicle.id()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status")
                            .value("AVAILABLE"));

            assertEquals("AVAILABLE", persistedStatus(vehicle.id()));

        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE id = ?",
                    vehicle.id());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldRejectRealDuplicateRegistration() throws Exception {

        createVehicle("INT4D56");

        try {
            performAuthenticated(post("/api/v1/vehicles")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(registrationJson("INT4D56")))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code")
                            .value("DUPLICATE_LICENSE_PLATE"));

            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM vehicles WHERE license_plate = ?",
                    Long.class,
                    "INT4D56");

            assertEquals(1L, count);

        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE license_plate = ?",
                    "INT4D56");
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPreserveStatusAfterInvalidOperation() throws Exception {

        VehicleResponse vehicle = createVehicle("INT5E67");

        try {
            service.startMaintenance(vehicle.id());

            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/start-trip",
                            vehicle.id()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code")
                            .value("INVALID_VEHICLE_STATE"));

            assertEquals(
                    "IN_MAINTENANCE",
                    persistedStatus(vehicle.id()));

        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE id = ?",
                    vehicle.id());
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPreserveMileageAfterInvalidUpdate() throws Exception {

        VehicleResponse vehicle = createVehicle("INT6F78");

        try {
            performAuthenticated(patch(
                            "/api/v1/vehicles/{id}/mileage",
                            vehicle.id())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"mileage": 5000}
                        """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code")
                            .value("INVALID_VEHICLE_DATA"));

            assertEquals(10000L, persistedMileage(vehicle.id()));

        } finally {
            jdbcTemplate.update(
                    "DELETE FROM vehicles WHERE id = ?",
                    vehicle.id());
        }
    }


    @Autowired
    private JwtTokenService jwtTokenService;

    private String accessToken;

    @BeforeEach
    void prepareAuthenticatedUser() {

        User user = new User(
                "Fleet Integration Test Administrator",
                "fleet-" + UUID.randomUUID() + "@example.com",
                "integration-test-password-hash",
                UserRole.ADMIN
        );

        user.activate();

        accessToken = jwtTokenService
                .generateAccessToken(user)
                .getTokenValue();

        assertNotNull(accessToken);
        assertFalse(accessToken.isBlank());
    }

    private ResultActions performAuthenticated(
            MockHttpServletRequestBuilder request
    ) throws Exception {

        return mockMvc.perform(
                request.header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                )
        );
    }

    @Test
    void shouldRejectAnonymousFleetRequest() throws Exception {

        mockMvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectInvalidFleetBearerToken() throws Exception {

        mockMvc.perform(
                get("/api/v1/vehicles")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                "Bearer invalid-token"
                        )
        ).andExpect(status().isUnauthorized());
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FleetTestSecurityConfiguration {

        @Bean
        @Order(0)
        SecurityFilterChain fleetIntegrationTestFilterChain(
                HttpSecurity http,
                JwtDecoder jwtDecoder
        ) throws Exception {

            http
                    .securityMatcher(
                            "/api/v1/vehicles",
                            "/api/v1/vehicles/**"
                    )

                    .csrf(configurer -> configurer.disable())

                    .formLogin(configurer -> configurer.disable())

                    .httpBasic(configurer -> configurer.disable())

                    .logout(configurer -> configurer.disable())

                    .requestCache(configurer -> configurer.disable())

                    .sessionManagement(session -> session
                            .sessionCreationPolicy(
                                    SessionCreationPolicy.STATELESS
                            )
                    )

                    .authorizeHttpRequests(authorize -> authorize
                            .anyRequest().authenticated()
                    )

                    .oauth2ResourceServer(resourceServer ->
                            resourceServer.jwt(jwt ->
                                    jwt.decoder(jwtDecoder)
                            )
                    );

            return http.build();
        }
    }
}

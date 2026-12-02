package com.wjlogistics.backend.fleet.api;

import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class VehicleAuthorizationIntegrationTest
        extends OperationsJwtTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;

    private static String bearer(String role) throws Exception {
        return "Bearer " + token(role);
    }

    private static String registration() {
        return """
                {
                    "licensePlate": "SEC1A23",
                    "manufacturer": "Volvo",
                    "model": "FH 540",
                    "manufacturingYear": 2024,
                    "type": "TRUCK",
                    "loadCapacityKg": 25000,
                    "mileage": 10000
                }
                """;
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "ADMIN", "MANAGER", "DISPATCHER", "VIEWER"
    })
    void shouldAllowAuthorizedReaders(String role)
            throws Exception {

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(role)))
                .andExpect(status().isOk());
    }

    @Test
    void shouldDenyDriverAccess() throws Exception {

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer("DRIVER")))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "MANAGER"})
    void shouldAllowAuthorizedRegistration(String role)
            throws Exception {

        mockMvc.perform(post("/api/v1/vehicles")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration()))
                .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "DISPATCHER", "DRIVER", "VIEWER"
    })
    void shouldDenyUnauthorizedRegistration(String role)
            throws Exception {

        mockMvc.perform(post("/api/v1/vehicles")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration()))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "DISPATCHER", "DRIVER", "VIEWER"
    })
    void shouldDenyUnauthorizedMutation(String role)
            throws Exception {

        mockMvc.perform(patch(
                        "/api/v1/vehicles/{id}/start-trip",
                        UUID.randomUUID())
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer(role)))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectUnknownRole() throws Exception {

        mockMvc.perform(get("/api/v1/vehicles")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer("SUPER_ADMIN")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectAnonymousMutation() throws Exception {

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectUnsupportedMethod() throws Exception {

        mockMvc.perform(delete(
                        "/api/v1/vehicles/{id}",
                        UUID.randomUUID())
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldDenyAuthenticationEndpoints() throws Exception {

        mockMvc.perform(post("/api/v1/auth/login")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer("ADMIN")))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldNotAuthorizeWithCookieAlone() throws Exception {

        mockMvc.perform(get("/api/v1/vehicles")
                        .cookie(new jakarta.servlet.http.Cookie(
                                "access_token", token("ADMIN"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldAllowAdminHealthAccess() throws Exception {

        mockMvc.perform(get("/actuator/health")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void shouldDenyViewerHealthAccess() throws Exception {

        mockMvc.perform(get("/actuator/health")
                        .header(
                                HttpHeaders.AUTHORIZATION,
                                bearer("VIEWER")))
                .andExpect(status().isForbidden());
    }
}

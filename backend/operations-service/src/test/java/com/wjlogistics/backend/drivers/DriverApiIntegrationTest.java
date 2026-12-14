package com.wjlogistics.backend.drivers;

import com.wjlogistics.backend.shared.security.jwt.OperationsJwtTestSupport;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.LocalDate;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class DriverApiIntegrationTest extends OperationsJwtTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    MockMvc mvc;

    private String bearer(String role) throws Exception {
        return "Bearer " + token(role);
    }

    private String registration() {
        return """
                {
                    "employeeCode": "drv-001",
                    "fullName": "Test Operator",
                    "licenseCategory": "CE",
                    "licenseExpiresOn": "%s"
                }
                """.formatted(LocalDate.now().plusYears(5));
    }

    private String register() throws Exception {
        return mvc.perform(post("/api/v1/drivers")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeCode").value("DRV-001"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void createsAndRetrievesPersistedDriver() throws Exception {
        String location = register();

        mvc.perform(get(location)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Test Operator"))
                .andExpect(jsonPath("$.licenseCategory").value("CE"));

        mvc.perform(get("/api/v1/drivers")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeCode").value("DRV-001"));
    }

    @Test
    void rejectsDuplicateEmployeeCode() throws Exception {
        register();

        mvc.perform(post("/api/v1/drivers")
                        .header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration()))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @ValueSource(strings = {"AVAILABLE", "UNAVAILABLE", "INACTIVE"})
    void changesDriverStatus(String next) throws Exception {
        String location = register();

        mvc.perform(patch(location + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + next + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(next));

        mvc.perform(get(location)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(jsonPath("$.status").value(next));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "MANAGER", "DISPATCHER", "VIEWER"})
    void permitsAuthorizedReaders(String role) throws Exception {
        mvc.perform(get("/api/v1/drivers")
                        .header("Authorization", bearer(role)))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRIVER", "DISPATCHER", "VIEWER"})
    void rejectsUnauthorizedMutations(String role) throws Exception {
        mvc.perform(post("/api/v1/drivers")
                        .header("Authorization", bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration()))
                .andExpect(status().isForbidden());

        mvc.perform(patch("/api/v1/drivers/" + UUID.randomUUID() + "/status")
                        .header("Authorization", bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/v1/drivers"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsExpiredLicenseAtRegistration() throws Exception {
        String body = registration().replace(
                LocalDate.now().plusYears(5).toString(),
                LocalDate.now().minusDays(2).toString()
        );

        mvc.perform(post("/api/v1/drivers")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidLicenseCategory() throws Exception {
        mvc.perform(post("/api/v1/drivers")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration().replace("\"CE\"", "\"INVALID\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsNotFoundForUnknownDriver() throws Exception {
        String path = "/api/v1/drivers/" + UUID.randomUUID();

        mvc.perform(get(path)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isNotFound());

        mvc.perform(patch(path + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"AVAILABLE\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsDriverAsReader() throws Exception {
        mvc.perform(get("/api/v1/drivers")
                        .header("Authorization", bearer("DRIVER")))
                .andExpect(status().isForbidden());
    }
}
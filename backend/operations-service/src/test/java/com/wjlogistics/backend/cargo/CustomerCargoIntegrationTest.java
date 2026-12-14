package com.wjlogistics.backend.cargo;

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

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class CustomerCargoIntegrationTest extends OperationsJwtTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    MockMvc mvc;

    private static String bearer(String role) throws Exception {
        return "Bearer " + token(role);
    }

    private String customerBody() {
        return """
                {
                    "customerCode": "cus-001",
                    "companyName": "Iberia Test Industries",
                    "city": "Zaragoza",
                    "countryCode": "es"
                }
                """;
    }

    private String createCustomer() throws Exception {
        String location = mvc.perform(post("/api/v1/customers")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerCode").value("CUS-001"))
                .andExpect(jsonPath("$.countryCode").value("ES"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getHeader("Location");

        return location.substring(location.lastIndexOf('/') + 1);
    }

    private String cargoBody(String customerId) {
        return """
                {
                    "reference": "crg-001",
                    "customerId": "%s",
                    "description": "Industrial equipment",
                    "weightKg": 12000,
                    "originCity": "Zaragoza",
                    "originCountry": "ES",
                    "destinationCity": "Lyon",
                    "destinationCountry": "FR"
                }
                """.formatted(customerId);
    }

    private String createCargo(String customerId) throws Exception {
        return mvc.perform(post("/api/v1/cargo")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cargoBody(customerId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("CRG-001"))
                .andExpect(jsonPath("$.customerId").value(customerId))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getHeader("Location");
    }

    @Test
    void createsAndReadsCustomerAndCargo() throws Exception {
        String id = createCustomer();
        String cargo = createCargo(id);

        mvc.perform(get("/api/v1/customers/" + id)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Iberia Test Industries"));

        mvc.perform(get("/api/v1/customers")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerCode").value("CUS-001"));

        mvc.perform(get(cargo)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.destinationCity").value("Lyon"));

        mvc.perform(get("/api/v1/cargo")
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reference").value("CRG-001"));
    }

    @Test
    void rejectsDuplicateCustomerAndCargoReferences() throws Exception {
        String id = createCustomer();
        createCargo(id);

        mvc.perform(post("/api/v1/customers")
                        .header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerBody()))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/v1/cargo")
                        .header("Authorization", bearer("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cargoBody(id)))
                .andExpect(status().isConflict());
    }

    @Test
    void blocksCargoForInactiveCustomerAndPermitsReactivation() throws Exception {
        String id = createCustomer();
        String path = "/api/v1/customers/" + id + "/status";

        mvc.perform(patch(path)
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE"));

        mvc.perform(post("/api/v1/cargo")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cargoBody(id)))
                .andExpect(status().isConflict());

        mvc.perform(patch(path)
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        createCargo(id);
    }

    @Test
    void rejectsUnknownCustomer() throws Exception {
        mvc.perform(post("/api/v1/cargo")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cargoBody(UUID.randomUUID().toString())))
                .andExpect(status().isNotFound());
    }

    @Test
    void updatesCargoAndPreventsReopeningCancelledOrders() throws Exception {
        String location = createCargo(createCustomer());

        for (String state : new String[]{"READY", "PENDING", "CANCELLED", "CANCELLED"}) {
            mvc.perform(patch(location + "/status")
                            .header("Authorization", bearer("MANAGER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"" + state + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value(state));
        }

        mvc.perform(patch(location + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isConflict());

        mvc.perform(get(location)
                        .header("Authorization", bearer("MANAGER")))
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void rejectsInvalidCustomerCountry() throws Exception {
        mvc.perform(post("/api/v1/customers")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerBody().replace("\"es\"", "\"ESP\"")))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.0001", "1000000000"})
    void rejectsInvalidWeight(String weight) throws Exception {
        mvc.perform(post("/api/v1/cargo")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cargoBody(createCustomer()).replace("12000", weight)))
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "MANAGER", "DISPATCHER", "VIEWER"})
    void permitsAuthorizedReaders(String role) throws Exception {
        for (String path : new String[]{"/api/v1/customers", "/api/v1/cargo"}) {
            mvc.perform(get(path)
                            .header("Authorization", bearer(role)))
                    .andExpect(status().isOk());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRIVER", "DISPATCHER", "VIEWER"})
    void rejectsUnauthorizedMutations(String role) throws Exception {
        String id = UUID.randomUUID().toString();

        mvc.perform(post("/api/v1/customers")
                        .header("Authorization", bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(customerBody()))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/cargo")
                        .header("Authorization", bearer(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cargoBody(id)))
                .andExpect(status().isForbidden());

        for (String path : new String[]{"/api/v1/customers", "/api/v1/cargo"}) {
            mvc.perform(patch(path + "/" + id + "/status")
                            .header("Authorization", bearer(role))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"ACTIVE\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void rejectsAnonymousAccessAndDriverDirectoryAccess() throws Exception {
        for (String path : new String[]{"/api/v1/customers", "/api/v1/cargo"}) {
            mvc.perform(get(path))
                    .andExpect(status().isUnauthorized());

            mvc.perform(get(path)
                            .header("Authorization", bearer("DRIVER")))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void returnsNotFoundForUnknownRecords() throws Exception {
        String id = UUID.randomUUID().toString();

        for (String path : new String[]{"/api/v1/customers", "/api/v1/cargo"}) {
            mvc.perform(get(path + "/" + id)
                            .header("Authorization", bearer("MANAGER")))
                    .andExpect(status().isNotFound());
        }

        mvc.perform(patch("/api/v1/customers/" + id + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound());

        mvc.perform(patch("/api/v1/cargo/" + id + "/status")
                        .header("Authorization", bearer("MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY\"}"))
                .andExpect(status().isNotFound());
    }
}

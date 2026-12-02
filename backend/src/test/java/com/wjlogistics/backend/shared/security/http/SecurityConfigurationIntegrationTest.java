package com.wjlogistics.backend.shared.security.http;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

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

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class SecurityConfigurationIntegrationTest
        extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName(
                "wjlogistics_http_security_test"
        );

        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldAllowAnonymousLoginRequest()
            throws Exception {

        mockMvc.perform(
                        post("/api/v1/auth/login").with(csrf().asHeader())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("{}")
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code")
                        .value("VALIDATION_ERROR"))
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/system/info",
            "/actuator/health",
            "/api/v1/vehicles",
            "/api/v1/auth/login",
            "/api/v1/unknown"
    })
    void shouldRejectAnonymousProtectedRequests(
            String path
    ) throws Exception {

        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.WWW_AUTHENTICATE,
                        startsWith("Bearer")
                ))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ));
    }

    @Test
    void shouldAllowAuthenticatedSystemInformation()
            throws Exception {

        mockMvc.perform(
                        get("/api/v1/system/info")
                                .with(jwt())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application")
                        .value("WJ LOGISTICS"))
                .andExpect(result -> assertNull(
                        result.getRequest().getSession(false)
                ));
    }

    @Test
    void shouldAllowAuthenticatedHealthCheck()
            throws Exception {

        mockMvc.perform(
                        get("/actuator/health")
                                .with(jwt())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("UP"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/vehicles",
            "/api/v1/vehicles/count",
            "/api/v1/unknown",
            "/api/v1/auth/login"
    })
    void shouldDenyUnapprovedAuthenticatedRoutes(
            String path
    ) throws Exception {

        mockMvc.perform(
                        get(path).with(jwt())
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldDenyAuthenticatedVehicleCreation()
            throws Exception {

        mockMvc.perform(
                        post("/api/v1/vehicles")
                                .with(jwt())
                                .contentType(
                                        MediaType.APPLICATION_JSON
                                )
                                .content("{}")
                )
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectMalformedBearerToken()
            throws Exception {

        mockMvc.perform(
                        get("/api/v1/system/info")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Bearer invalid-token"
                                )
                )
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.WWW_AUTHENTICATE,
                        startsWith("Bearer")
                ));
    }

    @Test
    void shouldRejectHttpBasicAuthentication()
            throws Exception {

        mockMvc.perform(
                        get("/api/v1/system/info")
                                .header(
                                        HttpHeaders.AUTHORIZATION,
                                        "Basic dGVzdDp0ZXN0"
                                )
                )
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.WWW_AUTHENTICATE,
                        startsWith("Bearer")
                ));
    }

    @Test
    void shouldProtectCacheOnUnauthorizedAuthRoute()
            throws Exception {

        mockMvc.perform(get("/api/v1/auth/login"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ));
    }

    @Test
    void shouldProtectCacheOnForbiddenAuthRoute()
            throws Exception {

        mockMvc.perform(
                        get("/api/v1/auth/login")
                                .with(jwt())
                )
                .andExpect(status().isForbidden())
                .andExpect(header().string(
                        HttpHeaders.CACHE_CONTROL,
                        "no-store"
                ))
                .andExpect(header().string(
                        HttpHeaders.PRAGMA,
                        "no-cache"
                ));
    }

    @Test
    void shouldApplyDefaultSecurityHeaders()
            throws Exception {

        mockMvc.perform(
                        get("/api/v1/system/info")
                                .with(jwt())
                )
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "X-Content-Type-Options",
                        "nosniff"
                ))
                .andExpect(header().string(
                        "X-Frame-Options",
                        "DENY"
                ));
    }
}

package com.wjlogistics.backend.shared.security.http;

import jakarta.servlet.Filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ActiveProfiles("monitoring")
@ContextConfiguration(classes = {
    MonitoringSecurityConfiguration.class,
    MonitoringSecurityConfigurationTest.TestWebConfiguration.class
})
@TestPropertySource(properties = {
    "management.server.port=9091",
    "management.server.address=127.0.0.1",
    "server.port=8082"
})
class MonitoringSecurityConfigurationTest {

    private static final int MANAGEMENT_PORT = 9091;
    private static final int APPLICATION_PORT = 8082;
    private static final String MANAGEMENT_ADDRESS = "127.0.0.1";

    @Autowired
    @Qualifier("monitoringSecurityFilterChain")
    private SecurityFilterChain monitoringChain;

    @Autowired
    @Qualifier("springSecurityFilterChain")
    private Filter securityFilter;

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .addFilters(securityFilter)
                .build();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, APPLICATION_PORT})
    void rejectsInvalidManagementPort(int port) {
        var configuration = new MonitoringSecurityConfiguration();

        var exception = assertThrows(
                IllegalStateException.class,
                () -> configuration.monitoringSecurityFilterChain(
                        null,
                        port,
                        MANAGEMENT_ADDRESS,
                        APPLICATION_PORT
                )
        );

        assertEquals(
                "Monitoring requires a separate management port",
                exception.getMessage()
        );
    }

    @Test
    void matchesDedicatedManagementInterface() {
        assertTrue(monitoringChain.matches(
                request(MANAGEMENT_PORT, MANAGEMENT_ADDRESS)
        ));
    }

    @Test
    void rejectsApplicationPort() {
        assertFalse(monitoringChain.matches(
                request(APPLICATION_PORT, MANAGEMENT_ADDRESS)
        ));
    }

    @Test
    void rejectsDifferentLocalAddress() {
        assertFalse(monitoringChain.matches(
                request(MANAGEMENT_PORT, "127.0.0.2")
        ));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/actuator/health",
        "/actuator/health/liveness",
        "/actuator/health/readiness",
        "/actuator/prometheus"
    })
    void permitsApprovedManagementGetEndpoints(String path)
            throws Exception {

        mockMvc.perform(get(path)
                        .with(localInterface(
                                MANAGEMENT_PORT,
                                MANAGEMENT_ADDRESS)))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/actuator/metrics",
        "/actuator/env",
        "/actuator/health/unknown",
        "/api/private"
    })
    void deniesUnapprovedManagementEndpoints(String path)
            throws Exception {

        mockMvc.perform(get(path)
                        .with(localInterface(
                                MANAGEMENT_PORT,
                                MANAGEMENT_ADDRESS)))
                .andExpect(status().isForbidden());
    }

    @Test
    void deniesNonGetManagementRequests() throws Exception {
        mockMvc.perform(head("/actuator/health")
                        .with(localInterface(
                                MANAGEMENT_PORT,
                                MANAGEMENT_ADDRESS)))
                .andExpect(status().isForbidden());
    }

    @Test
    void deniesAnonymousMetricsOnApplicationPort()
            throws Exception {

        mockMvc.perform(get("/actuator/prometheus")
                        .with(localInterface(
                                APPLICATION_PORT,
                                MANAGEMENT_ADDRESS)))
                .andExpect(status().isForbidden());
    }

    @Test
    void deniesAnonymousMetricsOnDifferentAddress()
            throws Exception {

        mockMvc.perform(get("/actuator/prometheus")
                        .with(localInterface(
                                MANAGEMENT_PORT,
                                "127.0.0.2")))
                .andExpect(status().isForbidden());
    }

    private static MockHttpServletRequest request(
            int port, String address) {

        var request = new MockHttpServletRequest(
                "GET", "/actuator/health"
        );

        request.setLocalPort(port);
        request.setLocalAddr(address);

        return request;
    }

    private static RequestPostProcessor localInterface(
            int port, String address) {

        return request -> {
            request.setLocalPort(port);
            request.setLocalAddr(address);
            return request;
        };
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebSecurity
    @EnableWebMvc
    static class TestWebConfiguration {

        @Bean
        @Order(Ordered.LOWEST_PRECEDENCE)
        SecurityFilterChain fallbackSecurityFilterChain(
                HttpSecurity http) throws Exception {

            return http
                    .authorizeHttpRequests(auth ->
                            auth.anyRequest().denyAll())
                    .build();
        }

        @Bean
        TestEndpoints testEndpoints() {
            return new TestEndpoints();
        }
    }

    @RestController
    static class TestEndpoints {

        @RequestMapping({
            "/actuator/health",
            "/actuator/health/liveness",
            "/actuator/health/readiness",
            "/actuator/prometheus",
            "/actuator/metrics",
            "/actuator/env",
            "/actuator/health/unknown",
            "/api/private"
        })
        String endpoint() {
            return "OK";
        }
    }
}

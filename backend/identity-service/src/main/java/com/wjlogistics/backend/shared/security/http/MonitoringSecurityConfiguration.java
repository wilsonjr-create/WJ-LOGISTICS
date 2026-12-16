package com.wjlogistics.backend.shared.security.http;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@Profile("monitoring")
public class MonitoringSecurityConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityFilterChain monitoringSecurityFilterChain(
            HttpSecurity http,
            @Value("${management.server.port}") int managementPort,
            @Value("${management.server.address}") String managementAddress,
            @Value("${server.port}") int applicationPort
    ) throws Exception {

        if (managementPort <= 0 || managementPort == applicationPort) {
            throw new IllegalStateException(
                    "Monitoring requires a separate management port");
        }

        return http
                .securityMatcher(request ->
                        request.getLocalPort() == managementPort
                        && managementAddress.equals(request.getLocalAddr()))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness",
                                "/actuator/prometheus")
                        .permitAll()
                        .anyRequest().denyAll())
                .build();
    }
}

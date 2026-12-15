package com.wjlogistics.backend.shared.security.http;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecurityConfiguration {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder decoder
    ) throws Exception {

        http
                .csrf(configurer -> configurer.disable())
                .formLogin(configurer -> configurer.disable())
                .httpBasic(configurer -> configurer.disable())
                .logout(configurer -> configurer.disable())
                .requestCache(configurer -> configurer.disable())
                .sessionManagement(session -> session
                        .sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS))
                .headers(Customizer.withDefaults())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/vehicles",
                                "/api/v1/vehicles/**",
                                "/api/v1/drivers",
                                "/api/v1/drivers/**",
                                "/api/v1/customers",
                                "/api/v1/customers/**",
                                "/api/v1/cargo",
                                "/api/v1/cargo/**",
                                "/api/v1/dispatches",
                                "/api/v1/dispatches/**",
                                "/api/v1/analytics/operations")
                        .hasAnyRole(
                                "ADMIN", "MANAGER",
                                "DISPATCHER", "VIEWER")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/vehicles",
                                "/api/v1/drivers",
                                "/api/v1/customers",
                                "/api/v1/cargo",
                                "/api/v1/dispatches")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/vehicles/**",
                                "/api/v1/drivers/**",
                                "/api/v1/customers/**",
                                "/api/v1/cargo/**",
                                "/api/v1/dispatches/**")
                        .hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/health")
                        .hasRole("ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resourceServer ->
                        resourceServer.jwt(jwt -> jwt
                                .decoder(decoder)
                                .jwtAuthenticationConverter(token ->
                                        new JwtAuthenticationToken(
                                                token,
                                                List.of(
                                                        new SimpleGrantedAuthority(
                                                                "ROLE_" + token.getClaimAsString("role"))),
                                                token.getSubject()))));

        return http.build();
    }
}

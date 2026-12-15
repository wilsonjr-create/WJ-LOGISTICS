package com.wjlogistics.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.CorsUtils;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

@Configuration(proxyBeanMethods = false)
public class GatewayCorsConfiguration {

    @Bean
    @Order(-100)
    public CorsWebFilter gatewayCorsWebFilter(
            @Value("${wjlogistics.gateway.cors.allowed-origins}")
            String configuredOrigins
    ) {

        CorsConfiguration configuration =
                new CorsConfiguration();

        configuration.setAllowedOrigins(
                parseOrigins(configuredOrigins));

        configuration.setAllowedMethods(List.of(
                "GET",
                "POST",
                "PUT",
                "PATCH",
                "DELETE",
                "OPTIONS"));

        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "X-XSRF-TOKEN"));

        configuration.setExposedHeaders(List.of(
                "X-Correlation-ID",
                "Location"));

        configuration.setAllowCredentials(true);

        configuration.setMaxAge(600L);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration(
                "/api/v1/auth/**", configuration);

        source.registerCorsConfiguration(
                "/api/v1/system/info", configuration);

        source.registerCorsConfiguration(
                "/api/v1/vehicles", configuration);

        source.registerCorsConfiguration(
                "/api/v1/vehicles/**", configuration);

        source.registerCorsConfiguration(
                "/api/v1/drivers", configuration);

        source.registerCorsConfiguration(
                "/api/v1/drivers/**", configuration);

        source.registerCorsConfiguration(
                "/api/v1/customers", configuration);

        source.registerCorsConfiguration(
                "/api/v1/customers/**", configuration);

        source.registerCorsConfiguration(
                "/api/v1/cargo", configuration);

        source.registerCorsConfiguration(
                "/api/v1/cargo/**", configuration);

        source.registerCorsConfiguration(
                "/api/v1/dispatches", configuration);

        source.registerCorsConfiguration(
                "/api/v1/dispatches/**", configuration);

        source.registerCorsConfiguration(
                "/api/v1/analytics/operations", configuration);

        // An unmatched browser preflight must be rejected
        // explicitly rather than returning an empty success.
        CorsConfiguration denyPreflight =
                new CorsConfiguration();

        return new CorsWebFilter(exchange -> {

            CorsConfiguration matched =
                    source.getCorsConfiguration(exchange);

            if (matched == null
                    && CorsUtils.isPreFlightRequest(
                            exchange.getRequest())) {

                return denyPreflight;
            }

            return matched;
        });
    }

    static List<String> parseOrigins(String configuredOrigins) {

        if (configuredOrigins == null
                || configuredOrigins.isBlank()) {

            throw new IllegalArgumentException(
                    "Gateway CORS origins are required");
        }

        return Arrays.stream(
                        configuredOrigins.split(",", -1))
                .map(origin -> Objects.requireNonNull(origin).strip())
                .map(GatewayCorsConfiguration::validateOrigin)
                .distinct()
                .toList();
    }

    private static String validateOrigin(String origin) {

        if (origin.isEmpty() || origin.contains("*")) {

            throw new IllegalArgumentException(
                    "Explicit HTTPS origin is required");
        }

        URI uri = URI.create(origin);

        if (!"https".equals(uri.getScheme())
                || uri.getHost() == null
                || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null
                || !uri.getRawPath().isEmpty()
                || uri.getPort() == 0
                || uri.getPort() > 65535) {

            throw new IllegalArgumentException(
                    "Invalid Gateway HTTPS origin");
        }

        return origin;
    }
}

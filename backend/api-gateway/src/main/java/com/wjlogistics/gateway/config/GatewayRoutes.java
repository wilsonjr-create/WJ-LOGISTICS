package com.wjlogistics.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class GatewayRoutes {

    @Bean
    public RouteLocator applicationRoutes(
            RouteLocatorBuilder builder,
            @Value("${wjlogistics.gateway.identity-uri}")
            String identityUri,
            @Value("${wjlogistics.gateway.operations-uri}")
            String operationsUri
    ) {

        return builder.routes()

                .route("identity-auth", route -> route
                        .path("/api/v1/auth/**")
                        .filters(filters -> filters.circuitBreaker(
                                breaker -> {
                                    breaker.setName("identity");
                                    breaker.setFallbackUri(
                                            "forward:/internal/fallback/identity");
                                    breaker.addStatusCode("500");
                                    breaker.addStatusCode("502");
                                    breaker.addStatusCode("503");
                                    breaker.addStatusCode("504");
                                }))
                        .uri(identityUri))

                .route("identity-system", route -> route
                        .path("/api/v1/system/info")
                        .filters(filters -> filters.circuitBreaker(
                                breaker -> {
                                    breaker.setName("identity");
                                    breaker.setFallbackUri(
                                            "forward:/internal/fallback/identity");
                                    breaker.addStatusCode("500");
                                    breaker.addStatusCode("502");
                                    breaker.addStatusCode("503");
                                    breaker.addStatusCode("504");
                                }))
                        .uri(identityUri))

                .route("operations-vehicles", route -> route
                        .path(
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
                        .filters(filters -> filters.circuitBreaker(
                                breaker -> {
                                    breaker.setName("operations");
                                    breaker.setFallbackUri(
                                            "forward:/internal/fallback/operations");
                                    breaker.addStatusCode("500");
                                    breaker.addStatusCode("502");
                                    breaker.addStatusCode("503");
                                    breaker.addStatusCode("504");
                                }))
                        .uri(operationsUri))

                .build();
    }
}

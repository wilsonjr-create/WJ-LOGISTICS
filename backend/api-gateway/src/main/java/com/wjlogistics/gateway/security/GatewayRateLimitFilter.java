package com.wjlogistics.gateway.security;

import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import org.springframework.web.util.pattern.PathPatternParser;

import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class GatewayRateLimitFilter
        implements WebFilter, Ordered {

    private static final PathPatternParser PATHS =
            new PathPatternParser();

    private static final RoutePatterns PATTERNS =
            new RoutePatterns();

    private static final byte[] RESPONSE = """
            {"code":"RATE_LIMIT_EXCEEDED","message":"Too many requests."}
            """.getBytes(StandardCharsets.UTF_8);

    private final RateLimiter authentication;

    private final RateLimiter operations;

    public GatewayRateLimitFilter(
            @Value("${wjlogistics.gateway.rate-limit.auth}")
            int authenticationLimit,
            @Value("${wjlogistics.gateway.rate-limit.operations}")
            int operationsLimit
    ) {

        authentication = limiter(
                "gateway-authentication",
                authenticationLimit);

        operations = limiter(
                "gateway-operations",
                operationsLimit);
    }

    private static RateLimiter limiter(
            String name,
            int limit
    ) {

        var configuration =
                RateLimiterConfig.custom()
                        .limitForPeriod(limit)
                        .limitRefreshPeriod(
                                Duration.ofMinutes(1))
                        .timeoutDuration(Duration.ZERO)
                        .build();

        return RateLimiter.of(
                name, configuration);
    }

    @Override
    public int getOrder() {
        return -50;
    }

    @Override
    public Mono<Void> filter(
            ServerWebExchange exchange,
            WebFilterChain chain
    ) {

        var request = exchange.getRequest();

        var path = request.getPath()
                .pathWithinApplication();

        RateLimiter selected;

        if (HttpMethod.POST.equals(request.getMethod())
                && (PATTERNS.login.matches(path)
                || PATTERNS.refresh.matches(path))) {

            selected = authentication;

        } else if (
                PATTERNS.vehicles.matches(path)
                || PATTERNS.vehicleChildren.matches(path)
                || PATTERNS.drivers.matches(path)
                || PATTERNS.driverChildren.matches(path)
                || PATTERNS.customers.matches(path)
                || PATTERNS.customerChildren.matches(path)
                || PATTERNS.cargo.matches(path)
                || PATTERNS.cargoChildren.matches(path)
                || PATTERNS.dispatches.matches(path)
                || PATTERNS.dispatchChildren.matches(path)
                || PATTERNS.analytics.matches(path)) {

            selected = operations;

        } else {

            return chain.filter(exchange);
        }

        if (selected.acquirePermission()) {

            return chain.filter(exchange);
        }

        var response = exchange.getResponse();

        response.setStatusCode(
                HttpStatus.TOO_MANY_REQUESTS);

        response.getHeaders().set(
                "Retry-After", "60");

        response.getHeaders().setCacheControl(
                "no-store");

        response.getHeaders().setContentType(
                MediaType.APPLICATION_JSON);

        var buffer = response.bufferFactory()
                .wrap(RESPONSE);

        return response.writeWith(
                Mono.just(buffer));
    }

    private static final class RoutePatterns {

        private final org.springframework.web.util.pattern.PathPattern login =
                PATHS.parse("/api/v1/auth/login");

        private final org.springframework.web.util.pattern.PathPattern refresh =
                PATHS.parse("/api/v1/auth/refresh");

        private final org.springframework.web.util.pattern.PathPattern vehicles =
                PATHS.parse("/api/v1/vehicles");

        private final org.springframework.web.util.pattern.PathPattern vehicleChildren =
                PATHS.parse("/api/v1/vehicles/**");

        private final org.springframework.web.util.pattern.PathPattern drivers =
                PATHS.parse("/api/v1/drivers");

        private final org.springframework.web.util.pattern.PathPattern driverChildren =
                PATHS.parse("/api/v1/drivers/**");

        private final org.springframework.web.util.pattern.PathPattern customers =
                PATHS.parse("/api/v1/customers");

        private final org.springframework.web.util.pattern.PathPattern customerChildren =
                PATHS.parse("/api/v1/customers/**");

        private final org.springframework.web.util.pattern.PathPattern cargo =
                PATHS.parse("/api/v1/cargo");

        private final org.springframework.web.util.pattern.PathPattern cargoChildren =
                PATHS.parse("/api/v1/cargo/**");

        private final org.springframework.web.util.pattern.PathPattern dispatches =
                PATHS.parse("/api/v1/dispatches");

        private final org.springframework.web.util.pattern.PathPattern dispatchChildren =
                PATHS.parse("/api/v1/dispatches/**");

        private final org.springframework.web.util.pattern.PathPattern analytics =
                PATHS.parse("/api/v1/analytics/operations");
    }
}

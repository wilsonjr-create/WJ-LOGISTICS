package com.wjlogistics.gateway.security;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;

import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GatewayRateLimitFilterTest {

    @Test
    void shouldRejectInvalidAuthenticationLimit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new GatewayRateLimitFilter(0, 10));
    }

    @Test
    void shouldRejectInvalidOperationsLimit() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new GatewayRateLimitFilter(10, -1));
    }

    @Test
    void shouldRunAfterCorsFilter() {

        assertEquals(
                -50,
                new GatewayRateLimitFilter(10, 10)
                        .getOrder());
    }

    @Test
    void shouldShareLoginAndRefreshQuota() {

        var filter = new GatewayRateLimitFilter(2, 10);
        var calls = new AtomicInteger();

        var login = exchange(
                MockServerHttpRequest
                        .post("/api/v1/auth/login"));

        var refresh = exchange(
                MockServerHttpRequest
                        .post("/api/v1/auth/refresh"));

        var excess = exchange(
                MockServerHttpRequest
                        .post("/api/v1/auth/login"));

        execute(filter, login, calls);
        execute(filter, refresh, calls);
        execute(filter, excess, calls);

        assertEquals(2, calls.get());

        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                excess.getResponse().getStatusCode());

        assertEquals(
                "60",
                excess.getResponse().getHeaders()
                        .getFirst("Retry-After"));

        assertEquals(
                "no-store",
                excess.getResponse().getHeaders()
                        .getCacheControl());

        String body = excess.getResponse()
                .getBodyAsString()
                .block(Duration.ofSeconds(2));

        assertTrue(body.contains(
                "RATE_LIMIT_EXCEEDED"));
    }

    @Test
    void shouldKeepOperationsQuotaIndependent() {

        var filter = new GatewayRateLimitFilter(1, 2);

        var calls = new AtomicInteger();

        execute(filter, exchange(
                MockServerHttpRequest
                        .post("/api/v1/auth/login")), calls);

        var excessAuth = exchange(
                MockServerHttpRequest
                        .post("/api/v1/auth/refresh"));

        execute(filter, excessAuth, calls);

        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                excessAuth.getResponse().getStatusCode());

        execute(filter, exchange(
                MockServerHttpRequest
                        .get("/api/v1/vehicles")), calls);

        execute(filter, exchange(
                MockServerHttpRequest
                        .get("/api/v1/vehicles/count")), calls);

        var excessOperations = exchange(
                MockServerHttpRequest
                        .get("/api/v1/vehicles"));

        execute(filter, excessOperations, calls);

        assertEquals(3, calls.get());

        assertEquals(
                HttpStatus.TOO_MANY_REQUESTS,
                excessOperations.getResponse()
                        .getStatusCode());
    }

    @Test
    void shouldNotLimitCsrfLogoutHealthOrUnknownRoutes() {

        var filter = new GatewayRateLimitFilter(1, 1);

        var calls = new AtomicInteger();

        for (int i = 0; i < 3; i++) {

            execute(filter, exchange(
                    MockServerHttpRequest
                            .get("/api/v1/auth/csrf")), calls);

            execute(filter, exchange(
                    MockServerHttpRequest
                            .post("/api/v1/auth/logout")), calls);

            execute(filter, exchange(
                    MockServerHttpRequest
                            .get("/actuator/health")), calls);

            execute(filter, exchange(
                    MockServerHttpRequest
                            .get("/api/v1/vehicles-extra")), calls);
        }

        assertEquals(12, calls.get());
    }

    @Test
    void shouldShareDriverAndVehicleOperationsQuota() {
        var filter = new GatewayRateLimitFilter(1, 2);
        var calls = new AtomicInteger();

        execute(filter, exchange(
                MockServerHttpRequest.get("/api/v1/drivers")), calls);

        execute(filter, exchange(
                MockServerHttpRequest.get("/api/v1/drivers/123")), calls);

        var excess = exchange(
                MockServerHttpRequest.get("/api/v1/vehicles"));

        execute(filter, excess, calls);

        assertEquals(2, calls.get());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                excess.getResponse().getStatusCode());
    }

    @Test
    void shouldShareCustomerAndCargoOperationsQuota() {
        var filter = new GatewayRateLimitFilter(1, 4);
        var calls = new AtomicInteger();

        for (String path : new String[]{
                "/api/v1/customers",
                "/api/v1/customers/123",
                "/api/v1/cargo",
                "/api/v1/cargo/123"
        }) {
            execute(filter, exchange(MockServerHttpRequest.get(path)), calls);
        }

        var excess = exchange(MockServerHttpRequest.get("/api/v1/vehicles"));
        execute(filter, excess, calls);

        assertEquals(4, calls.get());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                excess.getResponse().getStatusCode());
    }

    @Test
    void shouldShareDispatchOperationsQuota() {
        var filter = new GatewayRateLimitFilter(1, 2);
        var calls = new AtomicInteger();

        execute(filter, exchange(
                MockServerHttpRequest.get("/api/v1/dispatches")), calls);

        execute(filter, exchange(
                MockServerHttpRequest.get("/api/v1/dispatches/123")), calls);

        var excess = exchange(
                MockServerHttpRequest.get("/api/v1/vehicles"));

        execute(filter, excess, calls);

        assertEquals(2, calls.get());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                excess.getResponse().getStatusCode());
    }

    @Test
    void shouldShareAnalyticsOperationsQuota() {

        var filter = new GatewayRateLimitFilter(1, 2);
        var calls = new AtomicInteger();

        execute(filter, exchange(
                MockServerHttpRequest.get("/api/v1/analytics/operations")), calls);

        execute(filter, exchange(
                MockServerHttpRequest.get("/api/v1/dispatches")), calls);

        var excess = exchange(
                MockServerHttpRequest.get("/api/v1/analytics/operations"));

        execute(filter, excess, calls);

        assertEquals(2, calls.get());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS,
                excess.getResponse().getStatusCode());
    }

    private static MockServerWebExchange exchange(
            MockServerHttpRequest.BaseBuilder<?> builder
    ) {

        return MockServerWebExchange.from(
                builder.build());
    }

    private static void execute(
            GatewayRateLimitFilter filter,
            MockServerWebExchange exchange,
            AtomicInteger calls
    ) {

        WebFilterChain chain = request -> {

            calls.incrementAndGet();

            return Mono.empty();
        };

        filter.filter(exchange, chain)
                .block(Duration.ofSeconds(2));
    }
}

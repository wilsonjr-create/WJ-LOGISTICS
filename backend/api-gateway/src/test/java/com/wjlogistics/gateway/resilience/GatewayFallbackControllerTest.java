package com.wjlogistics.gateway.resilience;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ServerWebExchange;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GatewayFallbackControllerTest {

    private final GatewayFallbackController controller =
            new GatewayFallbackController();

    @Test
    void shouldRejectDirectIdentityFallback() {

        var exchange = mock(ServerWebExchange.class);

        var response = controller.identity(exchange);

        assertEquals(
                HttpStatus.NOT_FOUND,
                response.getStatusCode());

        assertNull(response.getBody());
    }

    @Test
    void shouldRejectDirectOperationsFallback() {

        var exchange = mock(ServerWebExchange.class);

        var response = controller.operations(exchange);

        assertEquals(
                HttpStatus.NOT_FOUND,
                response.getStatusCode());
    }

    @Test
    void shouldReturnSafeIdentityFailureResponse() {

        var exchange = failedExchange();

        var response = controller.identity(exchange);

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                response.getStatusCode());

        assertEquals(
                "identity",
                response.getBody().get("service"));

        assertEquals(
                "SERVICE_UNAVAILABLE",
                response.getBody().get("code"));

        assertEquals(
                "no-store",
                response.getHeaders().getCacheControl());

        assertFalse(response.getBody()
                .toString()
                .contains("sensitive-upstream-detail"));
    }

    @Test
    void shouldReturnSafeOperationsFailureResponse() {

        var response = controller.operations(
                failedExchange());

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                response.getStatusCode());

        assertEquals(
                "operations",
                response.getBody().get("service"));

        assertEquals(
                "SERVICE_UNAVAILABLE",
                response.getBody().get("code"));
    }

    private ServerWebExchange failedExchange() {

        var exchange = mock(ServerWebExchange.class);

        when(exchange.<Throwable>getAttribute(
                ServerWebExchangeUtils
                        .CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR))
                .thenReturn(new IllegalStateException(
                        "sensitive-upstream-detail"));

        return exchange;
    }
}

package com.wjlogistics.gateway.resilience;

import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;

import java.util.Map;

@RestController
@RequestMapping("/internal/fallback")
public class GatewayFallbackController {

    @RequestMapping("/identity")
    public ResponseEntity<Map<String, String>> identity(
            ServerWebExchange exchange
    ) {

        return fallback(exchange, "identity");
    }

    @RequestMapping("/operations")
    public ResponseEntity<Map<String, String>> operations(
            ServerWebExchange exchange
    ) {

        return fallback(exchange, "operations");
    }

    private ResponseEntity<Map<String, String>> fallback(
            ServerWebExchange exchange,
            String service
    ) {

        Throwable failure = exchange.getAttribute(
                ServerWebExchangeUtils
                        .CIRCUITBREAKER_EXECUTION_EXCEPTION_ATTR);

        if (failure == null) {

            return ResponseEntity.notFound().build();
        }

        return ResponseEntity
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Cache-Control", "no-store")
                .body(Map.of(
                        "code", "SERVICE_UNAVAILABLE",
                        "service", service,
                        "message",
                        "The requested service is temporarily unavailable."
                ));
    }
}

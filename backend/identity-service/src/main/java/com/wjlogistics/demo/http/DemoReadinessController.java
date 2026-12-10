package com.wjlogistics.demo.http;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * Internal readiness boundary.
 * Explicitly registered only in the standalone demo server.
 */
@RestController
public final class DemoReadinessController {

    private final BooleanSupplier readiness;

    public DemoReadinessController(BooleanSupplier readiness) {

        this.readiness = Objects.requireNonNull(
                readiness, "Readiness check is required"
        );
    }

    @GetMapping(
            path = "/internal/demo/ready",
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<Map<String, String>> ready() {

        boolean available;

        try {

            available = readiness.getAsBoolean();

        } catch (RuntimeException exception) {

            // Never disclose internal connection details.
            available = false;
        }

        return ResponseEntity.status(
                    available
                            ? HttpStatus.OK
                            : HttpStatus.SERVICE_UNAVAILABLE
                )
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .header("X-Content-Type-Options", "nosniff")
                .body(Map.of(
                        "status",
                        available ? "ready" : "unavailable"
                ));
    }
}

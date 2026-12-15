package com.wjlogistics.backend.cargo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Cargo(
        UUID id,
        String reference,
        UUID customerId,
        String description,
        BigDecimal weightKg,
        String originCity,
        String originCountry,
        String destinationCity,
        String destinationCountry,
        Status status,
        Instant createdAt,
        Instant updatedAt
) {
    public enum Status {
        PENDING, READY, CANCELLED, DELIVERED
    }
}

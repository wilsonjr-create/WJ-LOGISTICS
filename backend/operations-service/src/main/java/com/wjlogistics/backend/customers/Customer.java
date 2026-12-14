package com.wjlogistics.backend.customers;

import java.time.Instant;
import java.util.UUID;

public record Customer(
        UUID id,
        String customerCode,
        String companyName,
        String city,
        String countryCode,
        Status status,
        Instant createdAt,
        Instant updatedAt
) {
    public enum Status {
        ACTIVE, INACTIVE
    }
}

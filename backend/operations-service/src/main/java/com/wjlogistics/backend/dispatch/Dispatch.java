package com.wjlogistics.backend.dispatch;

import java.time.Instant;
import java.util.UUID;

public record Dispatch(
        UUID id,
        String reference,
        UUID cargoId,
        UUID vehicleId,
        UUID driverId,
        Status status,
        Instant createdAt,
        Instant startedAt,
        Instant endedAt
) {
    public enum Status {
        PLANNED, IN_TRANSIT, COMPLETED, CANCELLED
    }
}

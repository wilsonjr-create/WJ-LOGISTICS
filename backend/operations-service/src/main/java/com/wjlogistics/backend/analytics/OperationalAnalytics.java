package com.wjlogistics.backend.analytics;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record OperationalAnalytics(
        Instant generatedAt,
        String timeZone,
        LocalDate fromDate,
        LocalDate toDate,
        Fleet fleet,
        Drivers drivers,
        Dispatches dispatches,
        Deliveries deliveries,
        List<DailyDelivery> daily
) {

    public record Fleet(
            long total,
            long nonInactive,
            long available,
            long allocated,
            BigDecimal utilizationPercent
    ) {}

    public record Drivers(
            long total,
            long available,
            long reserved
    ) {}

    public record Dispatches(
            long planned,
            long inTransit,
            long completed,
            long cancelled
    ) {}

    public record Deliveries(
            long completed,
            BigDecimal weightKg,
            BigDecimal averageDurationSeconds
    ) {}

    public record DailyDelivery(
            LocalDate date,
            long completed,
            BigDecimal weightKg
    ) {}
}

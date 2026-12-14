package com.wjlogistics.backend.drivers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record Driver(
        UUID id,
        String employeeCode,
        String fullName,
        LicenseCategory licenseCategory,
        LocalDate licenseExpiresOn,
        Status status,
        Instant createdAt,
        Instant updatedAt
) {
    public enum LicenseCategory {
        B, C1, C1E, C, CE
    }

    public enum Status {
        AVAILABLE, UNAVAILABLE, INACTIVE
    }
}
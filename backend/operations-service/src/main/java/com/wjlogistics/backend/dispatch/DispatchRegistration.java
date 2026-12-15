package com.wjlogistics.backend.dispatch;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record DispatchRegistration(
        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9-]{0,39}")
        String reference,

        @NotNull UUID cargoId,
        @NotNull UUID vehicleId,
        @NotNull UUID driverId
) {}

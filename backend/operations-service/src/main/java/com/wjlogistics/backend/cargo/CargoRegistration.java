package com.wjlogistics.backend.cargo;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.UUID;

public record CargoRegistration(
        @NotBlank
        @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9-]{0,39}")
        String reference,

        @NotNull UUID customerId,

        @NotBlank @Size(max = 300)
        String description,

        @NotNull @Positive @Digits(integer = 9, fraction = 3)
        BigDecimal weightKg,

        @NotBlank @Size(max = 100)
        String originCity,

        @NotBlank @Pattern(regexp = "[A-Za-z]{2}")
        String originCountry,

        @NotBlank @Size(max = 100)
        String destinationCity,

        @NotBlank @Pattern(regexp = "[A-Za-z]{2}")
        String destinationCountry
) {}

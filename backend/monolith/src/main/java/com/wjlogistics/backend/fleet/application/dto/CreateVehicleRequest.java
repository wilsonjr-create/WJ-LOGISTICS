package com.wjlogistics.backend.fleet.application.dto;

import com.wjlogistics.backend.fleet.domain.VehicleType;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreateVehicleRequest(

        @NotBlank
        @Size(max = 20)
        String licensePlate,

        @NotBlank
        @Size(max = 100)
        String manufacturer,

        @NotBlank
        @Size(max = 100)
        String model,

        @Min(1900)
        int manufacturingYear,

        @NotNull
        VehicleType type,

        @NotNull
        @PositiveOrZero
        BigDecimal loadCapacityKg,

        @PositiveOrZero
        long mileage

) {}

package com.wjlogistics.backend.fleet.application.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record UpdateMileageRequest(

        @NotNull
        @PositiveOrZero
        Long mileage

) {}

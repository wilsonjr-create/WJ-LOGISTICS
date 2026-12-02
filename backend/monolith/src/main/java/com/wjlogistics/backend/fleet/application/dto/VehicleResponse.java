package com.wjlogistics.backend.fleet.application.dto;

import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record VehicleResponse(

        UUID id,
        String licensePlate,
        String manufacturer,
        String model,
        int manufacturingYear,
        VehicleType type,
        BigDecimal loadCapacityKg,
        long mileage,
        VehicleStatus status,
        Instant createdAt,
        Instant updatedAt

) {

    public static VehicleResponse from(Vehicle vehicle) {

        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getLicensePlate(),
                vehicle.getManufacturer(),
                vehicle.getModel(),
                vehicle.getManufacturingYear(),
                vehicle.getType(),
                vehicle.getLoadCapacityKg(),
                vehicle.getMileage(),
                vehicle.getStatus(),
                vehicle.getCreatedAt(),
                vehicle.getUpdatedAt()
        );
    }
}

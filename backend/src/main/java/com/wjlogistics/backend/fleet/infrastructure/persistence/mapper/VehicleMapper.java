package com.wjlogistics.backend.fleet.infrastructure.persistence.mapper;

import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.infrastructure.persistence.entity.VehicleJpaEntity;

import java.util.Objects;

public final class VehicleMapper {

    private VehicleMapper() {
    }

    public static VehicleJpaEntity toEntity(Vehicle vehicle) {

        Objects.requireNonNull(vehicle, "Vehicle is required");

        return new VehicleJpaEntity(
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

    public static Vehicle toDomain(VehicleJpaEntity entity) {

        Objects.requireNonNull(entity, "Vehicle entity is required");

        return Vehicle.restore(
                entity.getId(),
                entity.getLicensePlate(),
                entity.getManufacturer(),
                entity.getModel(),
                entity.getManufacturingYear(),
                entity.getType(),
                entity.getLoadCapacityKg(),
                entity.getMileage(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}

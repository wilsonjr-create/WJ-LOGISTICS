package com.wjlogistics.backend.fleet.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public class Vehicle {

    private final UUID id;
    private final String licensePlate;
    private final String manufacturer;
    private final String model;
    private final int manufacturingYear;
    private final VehicleType type;
    private final BigDecimal loadCapacityKg;
    private final Instant createdAt;

    private long mileage;
    private VehicleStatus status;
    private Instant updatedAt;

    public Vehicle(
            String licensePlate,
            String manufacturer,
            String model,
            int manufacturingYear,
            VehicleType type,
            BigDecimal loadCapacityKg,
            long mileage
    ) {
        this.id = UUID.randomUUID();

        this.licensePlate = requireText(
                licensePlate, "License plate"
        ).toUpperCase(Locale.ROOT);

        this.manufacturer = requireText(
                manufacturer, "Manufacturer"
        );

        this.model = requireText(model, "Model");

        if (manufacturingYear < 1900
                || manufacturingYear > Year.now().getValue() + 1) {
            throw new IllegalArgumentException(
                    "Invalid manufacturing year"
            );
        }

        this.manufacturingYear = manufacturingYear;
        this.type = Objects.requireNonNull(type);

        if (loadCapacityKg == null
                || loadCapacityKg.signum() < 0) {
            throw new IllegalArgumentException(
                    "Invalid load capacity"
            );
        }

        if (mileage < 0) {
            throw new IllegalArgumentException(
                    "Mileage cannot be negative"
            );
        }

        this.loadCapacityKg = loadCapacityKg;
        this.mileage = mileage;
        this.status = VehicleStatus.AVAILABLE;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    private static String requireText(
            String value, String field
    ) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    field + " is required"
            );
        }

        return value.trim();
    }

    public void updateMileage(long newMileage) {
        if (newMileage < this.mileage) {
            throw new IllegalArgumentException(
                    "Mileage cannot decrease"
            );
        }

        this.mileage = newMileage;
        this.updatedAt = Instant.now();
    }

    public void startTrip() {
        requireStatus(VehicleStatus.AVAILABLE);
        changeStatus(VehicleStatus.IN_TRANSIT);
    }

    public void finishTrip() {
        requireStatus(VehicleStatus.IN_TRANSIT);
        changeStatus(VehicleStatus.AVAILABLE);
    }

    public void startMaintenance() {
        requireStatus(VehicleStatus.AVAILABLE);
        changeStatus(VehicleStatus.IN_MAINTENANCE);
    }

    public void finishMaintenance() {
        requireStatus(VehicleStatus.IN_MAINTENANCE);
        changeStatus(VehicleStatus.AVAILABLE);
    }

    public void markOutOfService() {
        requireStatus(VehicleStatus.AVAILABLE);
        changeStatus(VehicleStatus.OUT_OF_SERVICE);
    }

    public void restoreService() {
        requireStatus(VehicleStatus.OUT_OF_SERVICE);
        changeStatus(VehicleStatus.AVAILABLE);
    }

    public void deactivate() {
        requireStatus(VehicleStatus.AVAILABLE);
        changeStatus(VehicleStatus.INACTIVE);
    }

    public void reactivate() {
        requireStatus(VehicleStatus.INACTIVE);
        changeStatus(VehicleStatus.AVAILABLE);
    }

    private void requireStatus(VehicleStatus expected) {
        if (this.status != expected) {
            throw new IllegalStateException(
                    "Operation not allowed for vehicle status: "
                            + this.status
            );
        }
    }

    private void changeStatus(VehicleStatus newStatus) {
        this.status = newStatus;
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public String getManufacturer() {
        return manufacturer;
    }

    public String getModel() {
        return model;
    }

    public int getManufacturingYear() {
        return manufacturingYear;
    }

    public VehicleType getType() {
        return type;
    }

    public BigDecimal getLoadCapacityKg() {
        return loadCapacityKg;
    }

    public long getMileage() {
        return mileage;
    }

    public VehicleStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}

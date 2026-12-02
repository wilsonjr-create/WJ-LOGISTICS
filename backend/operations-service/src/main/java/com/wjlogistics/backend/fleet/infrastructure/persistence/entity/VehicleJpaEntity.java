package com.wjlogistics.backend.fleet.infrastructure.persistence.entity;

import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
public class VehicleJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "license_plate", nullable = false, unique = true, length = 20)
    private String licensePlate;

    @Column(name = "manufacturer", nullable = false, length = 100)
    private String manufacturer;

    @Column(name = "model", nullable = false, length = 100)
    private String model;

    @Column(name = "manufacturing_year", nullable = false)
    private int manufacturingYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 30)
    private VehicleType type;

    @Column(name = "load_capacity_kg", nullable = false, columnDefinition = "NUMERIC")
    private BigDecimal loadCapacityKg;

    @Column(name = "mileage", nullable = false)
    private long mileage;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private VehicleStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected VehicleJpaEntity() {
    }

    public VehicleJpaEntity(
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
        this.id = id;
        this.licensePlate = licensePlate;
        this.manufacturer = manufacturer;
        this.model = model;
        this.manufacturingYear = manufacturingYear;
        this.type = type;
        this.loadCapacityKg = loadCapacityKg;
        this.mileage = mileage;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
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

package com.wjlogistics.backend.fleet.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VehicleRestorationTest {

    private static final UUID ID = UUID.randomUUID();

    private static final Instant CREATED_AT =
            Instant.parse("2025-01-10T10:00:00Z");

    private static final Instant UPDATED_AT =
            Instant.parse("2025-02-15T14:30:00Z");

    private Vehicle restoreVehicle(
            UUID id,
            VehicleStatus status,
            Instant createdAt,
            Instant updatedAt
    ) {
        return Vehicle.restore(
                id,
                "WJL1A23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                45000L,
                status,
                createdAt,
                updatedAt
        );
    }

    @Test
    void shouldRestoreAllVehicleProperties() {

        Vehicle vehicle = restoreVehicle(
                ID,
                VehicleStatus.IN_TRANSIT,
                CREATED_AT,
                UPDATED_AT
        );

        assertAll(
                () -> assertEquals(ID, vehicle.getId()),
                () -> assertEquals("WJL1A23", vehicle.getLicensePlate()),
                () -> assertEquals("Volvo", vehicle.getManufacturer()),
                () -> assertEquals("FH 540", vehicle.getModel()),
                () -> assertEquals(2024, vehicle.getManufacturingYear()),
                () -> assertEquals(VehicleType.TRUCK, vehicle.getType()),
                () -> assertEquals(new BigDecimal("25000"), vehicle.getLoadCapacityKg()),
                () -> assertEquals(45000L, vehicle.getMileage()),
                () -> assertEquals(VehicleStatus.IN_TRANSIT, vehicle.getStatus()),
                () -> assertEquals(CREATED_AT, vehicle.getCreatedAt()),
                () -> assertEquals(UPDATED_AT, vehicle.getUpdatedAt())
        );
    }

    @Test
    void shouldRejectNullId() {
        assertThrows(
                NullPointerException.class,
                () -> restoreVehicle(
                        null,
                        VehicleStatus.AVAILABLE,
                        CREATED_AT,
                        UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullStatus() {
        assertThrows(
                NullPointerException.class,
                () -> restoreVehicle(
                        ID,
                        null,
                        CREATED_AT,
                        UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullCreatedAt() {
        assertThrows(
                NullPointerException.class,
                () -> restoreVehicle(
                        ID,
                        VehicleStatus.AVAILABLE,
                        null,
                        UPDATED_AT
                )
        );
    }

    @Test
    void shouldRejectNullUpdatedAt() {
        assertThrows(
                NullPointerException.class,
                () -> restoreVehicle(
                        ID,
                        VehicleStatus.AVAILABLE,
                        CREATED_AT,
                        null
                )
        );
    }

    @Test
    void shouldRejectInvalidTimestampOrder() {
        assertThrows(
                IllegalArgumentException.class,
                () -> restoreVehicle(
                        ID,
                        VehicleStatus.AVAILABLE,
                        UPDATED_AT,
                        CREATED_AT
                )
        );
    }

    @Test
    void shouldAllowEqualTimestamps() {

        Vehicle vehicle = restoreVehicle(
                ID,
                VehicleStatus.AVAILABLE,
                CREATED_AT,
                CREATED_AT
        );

        assertEquals(
                vehicle.getCreatedAt(),
                vehicle.getUpdatedAt()
        );
    }

    @Test
    void shouldPreserveBusinessRulesAfterRestoration() {

        Vehicle vehicle = restoreVehicle(
                ID,
                VehicleStatus.IN_TRANSIT,
                CREATED_AT,
                UPDATED_AT
        );

        assertThrows(
                IllegalStateException.class,
                vehicle::startMaintenance
        );

        vehicle.finishTrip();

        assertEquals(VehicleStatus.AVAILABLE, vehicle.getStatus());
        assertEquals(ID, vehicle.getId());
        assertEquals(CREATED_AT, vehicle.getCreatedAt());
        assertFalse(vehicle.getUpdatedAt().isBefore(UPDATED_AT));
    }
}

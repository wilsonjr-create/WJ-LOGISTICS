package com.wjlogistics.backend.fleet.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class VehicleOperationsTest {

    private Vehicle createVehicle() {
        return new Vehicle(
                "ABC1D23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000
        );
    }

    @Test
    void shouldStartMaintenance() {
        Vehicle vehicle = createVehicle();

        vehicle.startMaintenance();

        assertEquals(
                VehicleStatus.IN_MAINTENANCE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldFinishMaintenance() {
        Vehicle vehicle = createVehicle();

        vehicle.startMaintenance();
        vehicle.finishMaintenance();

        assertEquals(
                VehicleStatus.AVAILABLE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRejectMaintenanceDuringTrip() {
        Vehicle vehicle = createVehicle();

        vehicle.startTrip();

        assertThrows(
                IllegalStateException.class,
                vehicle::startMaintenance
        );

        assertEquals(
                VehicleStatus.IN_TRANSIT,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRejectTripDuringMaintenance() {
        Vehicle vehicle = createVehicle();

        vehicle.startMaintenance();

        assertThrows(
                IllegalStateException.class,
                vehicle::startTrip
        );
    }

    @Test
    void shouldRejectFinishingNonexistentMaintenance() {
        Vehicle vehicle = createVehicle();

        assertThrows(
                IllegalStateException.class,
                vehicle::finishMaintenance
        );
    }

    @Test
    void shouldMarkVehicleOutOfService() {
        Vehicle vehicle = createVehicle();

        vehicle.markOutOfService();

        assertEquals(
                VehicleStatus.OUT_OF_SERVICE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRestoreVehicleService() {
        Vehicle vehicle = createVehicle();

        vehicle.markOutOfService();
        vehicle.restoreService();

        assertEquals(
                VehicleStatus.AVAILABLE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRejectTripWhenOutOfService() {
        Vehicle vehicle = createVehicle();

        vehicle.markOutOfService();

        assertThrows(
                IllegalStateException.class,
                vehicle::startTrip
        );
    }

    @Test
    void shouldDeactivateVehicle() {
        Vehicle vehicle = createVehicle();

        vehicle.deactivate();

        assertEquals(
                VehicleStatus.INACTIVE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldReactivateVehicle() {
        Vehicle vehicle = createVehicle();

        vehicle.deactivate();
        vehicle.reactivate();

        assertEquals(
                VehicleStatus.AVAILABLE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRejectDeactivationDuringTrip() {
        Vehicle vehicle = createVehicle();

        vehicle.startTrip();

        assertThrows(
                IllegalStateException.class,
                vehicle::deactivate
        );
    }

    @Test
    void shouldRejectTripWhenVehicleIsInactive() {
        Vehicle vehicle = createVehicle();

        vehicle.deactivate();

        assertThrows(
                IllegalStateException.class,
                vehicle::startTrip
        );
    }
}

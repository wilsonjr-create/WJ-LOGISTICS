package com.wjlogistics.backend.fleet.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class VehicleTest {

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
    void shouldCreateVehicleSuccessfully() {

        Vehicle vehicle = createVehicle();

        assertNotNull(vehicle.getId());
        assertEquals("ABC1D23", vehicle.getLicensePlate());
        assertEquals("Volvo", vehicle.getManufacturer());
        assertEquals("FH 540", vehicle.getModel());
        assertEquals(2024, vehicle.getManufacturingYear());
        assertEquals(VehicleType.TRUCK, vehicle.getType());
        assertEquals(VehicleStatus.AVAILABLE, vehicle.getStatus());
        assertEquals(10000L, vehicle.getMileage());
        assertNotNull(vehicle.getCreatedAt());
    }

    @Test
    void shouldNormalizeLicensePlate() {

        Vehicle vehicle = new Vehicle(
                " abc1d23 ",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                0
        );

        assertEquals("ABC1D23", vehicle.getLicensePlate());
    }

    @Test
    void shouldRejectEmptyLicensePlate() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Vehicle(
                        "",
                        "Volvo",
                        "FH 540",
                        2024,
                        VehicleType.TRUCK,
                        new BigDecimal("25000"),
                        0
                )
        );
    }

    @Test
    void shouldRejectNegativeMileage() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Vehicle(
                        "ABC1D23",
                        "Volvo",
                        "FH 540",
                        2024,
                        VehicleType.TRUCK,
                        new BigDecimal("25000"),
                        -100
                )
        );
    }

    @Test
    void shouldRejectNegativeLoadCapacity() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Vehicle(
                        "ABC1D23",
                        "Volvo",
                        "FH 540",
                        2024,
                        VehicleType.TRUCK,
                        new BigDecimal("-500"),
                        0
                )
        );
    }

    @Test
    void shouldRejectInvalidManufacturingYear() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new Vehicle(
                        "ABC1D23",
                        "Volvo",
                        "FH 540",
                        1800,
                        VehicleType.TRUCK,
                        new BigDecimal("25000"),
                        0
                )
        );
    }

    @Test
    void shouldUpdateMileageSuccessfully() {

        Vehicle vehicle = createVehicle();

        vehicle.updateMileage(15000);

        assertEquals(15000L, vehicle.getMileage());
    }

    @Test
    void shouldRejectMileageDecrease() {

        Vehicle vehicle = createVehicle();

        assertThrows(
                IllegalArgumentException.class,
                () -> vehicle.updateMileage(5000)
        );

        assertEquals(10000L, vehicle.getMileage());
    }

    @Test
    void shouldStartTripSuccessfully() {

        Vehicle vehicle = createVehicle();

        vehicle.startTrip();

        assertEquals(
                VehicleStatus.IN_TRANSIT,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRejectTripWhenVehicleIsUnavailable() {

        Vehicle vehicle = createVehicle();

        vehicle.startTrip();

        assertThrows(
                IllegalStateException.class,
                vehicle::startTrip
        );
    }

    @Test
    void shouldFinishTripSuccessfully() {

        Vehicle vehicle = createVehicle();

        vehicle.startTrip();
        vehicle.finishTrip();

        assertEquals(
                VehicleStatus.AVAILABLE,
                vehicle.getStatus()
        );
    }

    @Test
    void shouldRejectFinishingTripWithoutStarting() {

        Vehicle vehicle = createVehicle();

        assertThrows(
                IllegalStateException.class,
                vehicle::finishTrip
        );
    }
}

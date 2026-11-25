package com.wjlogistics.backend.fleet.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Year;

import static org.junit.jupiter.api.Assertions.*;

class VehicleValidationTest {

    private Vehicle createVehicle(
            String plate,
            String manufacturer,
            String model,
            int year,
            VehicleType type,
            BigDecimal capacity,
            long mileage
    ) {
        return new Vehicle(
                plate, manufacturer, model,
                year, type, capacity, mileage
        );
    }

    @Test
    void shouldRejectNullLicensePlate() {
        assertThrows(IllegalArgumentException.class, () ->
                createVehicle(
                        null, "Volvo", "FH 540",
                        2024, VehicleType.TRUCK,
                        new BigDecimal("25000"), 10000
                )
        );
    }

    @Test
    void shouldRejectNullManufacturer() {
        assertThrows(IllegalArgumentException.class, () ->
                createVehicle(
                        "ABC1D23", null, "FH 540",
                        2024, VehicleType.TRUCK,
                        new BigDecimal("25000"), 10000
                )
        );
    }

    @Test
    void shouldRejectBlankModel() {
        assertThrows(IllegalArgumentException.class, () ->
                createVehicle(
                        "ABC1D23", "Volvo", " ",
                        2024, VehicleType.TRUCK,
                        new BigDecimal("25000"), 10000
                )
        );
    }

    @Test
    void shouldRejectFutureManufacturingYear() {
        assertThrows(IllegalArgumentException.class, () ->
                createVehicle(
                        "ABC1D23", "Volvo", "FH 540",
                        Year.now().getValue() + 2,
                        VehicleType.TRUCK,
                        new BigDecimal("25000"), 10000
                )
        );
    }

    @Test
    void shouldRejectNullLoadCapacity() {
        assertThrows(IllegalArgumentException.class, () ->
                createVehicle(
                        "ABC1D23", "Volvo", "FH 540",
                        2024, VehicleType.TRUCK,
                        null, 10000
                )
        );
    }

    @Test
    void shouldRejectNullVehicleType() {
        assertThrows(NullPointerException.class, () ->
                createVehicle(
                        "ABC1D23", "Volvo", "FH 540",
                        2024, null,
                        new BigDecimal("25000"), 10000
                )
        );
    }

    @Test
    void shouldAcceptZeroMileageAndCapacity() {
        Vehicle vehicle = createVehicle(
                "ABC1D23", "Volvo", "FH 540",
                2024, VehicleType.TRUCK,
                BigDecimal.ZERO, 0
        );

        assertEquals(0L, vehicle.getMileage());
        assertEquals(BigDecimal.ZERO, vehicle.getLoadCapacityKg());
    }

    @Test
    void shouldAcceptMaximumManufacturingYear() {
        int maximumYear = Year.now().getValue() + 1;

        Vehicle vehicle = createVehicle(
                "ABC1D23", "Volvo", "FH 540",
                maximumYear, VehicleType.TRUCK,
                new BigDecimal("25000"), 0
        );

        assertEquals(maximumYear, vehicle.getManufacturingYear());
    }
}

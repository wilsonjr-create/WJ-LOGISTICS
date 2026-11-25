package com.wjlogistics.backend.fleet.application;

import com.wjlogistics.backend.fleet.application.dto.VehicleResponse;
import com.wjlogistics.backend.fleet.domain.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VehicleServiceOperationsTest {

    enum Operation {
        FINISH_TRIP,
        START_MAINTENANCE,
        FINISH_MAINTENANCE,
        MARK_OUT_OF_SERVICE,
        RESTORE_SERVICE,
        DEACTIVATE,
        REACTIVATE
    }

    @ParameterizedTest(name = "Vehicle operation: {0}")
    @EnumSource(Operation.class)
    void shouldExecuteAndPersistOperation(Operation operation) {

        VehicleRepository repository = mock(VehicleRepository.class);
        VehicleService service = new VehicleService(repository);

        Vehicle vehicle = new Vehicle(
                "ABC1D23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000
        );

        switch (operation) {
            case FINISH_TRIP -> vehicle.startTrip();
            case FINISH_MAINTENANCE -> vehicle.startMaintenance();
            case RESTORE_SERVICE -> vehicle.markOutOfService();
            case REACTIVATE -> vehicle.deactivate();
            default -> {}
        }

        when(repository.findByIdForUpdate(vehicle.getId()))
                .thenReturn(Optional.of(vehicle));

        when(repository.save(vehicle))
                .thenReturn(vehicle);

        VehicleResponse response = switch (operation) {
            case FINISH_TRIP ->
                    service.finishTrip(vehicle.getId());

            case START_MAINTENANCE ->
                    service.startMaintenance(vehicle.getId());

            case FINISH_MAINTENANCE ->
                    service.finishMaintenance(vehicle.getId());

            case MARK_OUT_OF_SERVICE ->
                    service.markOutOfService(vehicle.getId());

            case RESTORE_SERVICE ->
                    service.restoreService(vehicle.getId());

            case DEACTIVATE ->
                    service.deactivate(vehicle.getId());

            case REACTIVATE ->
                    service.reactivate(vehicle.getId());
        };

        VehicleStatus expectedStatus = switch (operation) {
            case START_MAINTENANCE ->
                    VehicleStatus.IN_MAINTENANCE;

            case MARK_OUT_OF_SERVICE ->
                    VehicleStatus.OUT_OF_SERVICE;

            case DEACTIVATE ->
                    VehicleStatus.INACTIVE;

            default ->
                    VehicleStatus.AVAILABLE;
        };

        assertEquals(expectedStatus, response.status());
        assertEquals(vehicle.getId(), response.id());

        verify(repository).findByIdForUpdate(vehicle.getId());
        verify(repository).save(vehicle);
    }
}


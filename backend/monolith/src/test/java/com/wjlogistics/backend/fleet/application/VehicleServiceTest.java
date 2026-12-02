package com.wjlogistics.backend.fleet.application;

import com.wjlogistics.backend.fleet.application.dto.*;
import com.wjlogistics.backend.fleet.application.exception.*;
import com.wjlogistics.backend.fleet.domain.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VehicleServiceTest {

    private VehicleRepository repository;
    private VehicleService service;

    @BeforeEach
    void setUp() {
        repository = mock(VehicleRepository.class);
        service = new VehicleService(repository);
    }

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

    private CreateVehicleRequest createRequest() {
        return new CreateVehicleRequest(
                "abc1d23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000
        );
    }

    @Test
    void shouldCreateVehicle() {
        when(repository.existsByLicensePlate("ABC1D23"))
                .thenReturn(false);

        when(repository.save(any(Vehicle.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        VehicleResponse response = service.create(createRequest());

        assertNotNull(response.id());
        assertEquals("ABC1D23", response.licensePlate());
        assertEquals(VehicleStatus.AVAILABLE, response.status());

        verify(repository).save(any(Vehicle.class));
    }

    @Test
    void shouldRejectDuplicateLicensePlate() {
        when(repository.existsByLicensePlate("ABC1D23"))
                .thenReturn(true);

        assertThrows(
                DuplicateLicensePlateException.class,
                () -> service.create(createRequest())
        );

        verify(repository, never()).save(any(Vehicle.class));
    }

    @Test
    void shouldFindVehicleById() {
        Vehicle vehicle = createVehicle();

        when(repository.findById(vehicle.getId()))
                .thenReturn(Optional.of(vehicle));

        VehicleResponse response = service.findById(vehicle.getId());

        assertEquals(vehicle.getId(), response.id());
    }

    @Test
    void shouldThrowWhenVehicleNotFound() {
        UUID id = UUID.randomUUID();

        when(repository.findById(id))
                .thenReturn(Optional.empty());

        assertThrows(
                VehicleNotFoundException.class,
                () -> service.findById(id)
        );
    }

    @Test
    void shouldListVehicles() {
        when(repository.findAll())
                .thenReturn(List.of(createVehicle()));

        assertEquals(1, service.findAll().size());
    }

    @Test
    void shouldReturnEmptyVehicleList() {
        when(repository.findAll())
                .thenReturn(List.of());

        assertTrue(service.findAll().isEmpty());
    }

    @Test
    void shouldFilterVehiclesByStatus() {
        when(repository.findByStatus(VehicleStatus.AVAILABLE))
                .thenReturn(List.of(createVehicle()));

        assertEquals(
                1,
                service.findByStatus(VehicleStatus.AVAILABLE).size()
        );
    }

    @Test
    void shouldFilterVehiclesByType() {
        when(repository.findByType(VehicleType.TRUCK))
                .thenReturn(List.of(createVehicle()));

        assertEquals(
                1,
                service.findByType(VehicleType.TRUCK).size()
        );
    }

    @Test
    void shouldCountVehicles() {
        when(repository.count()).thenReturn(10L);

        assertEquals(10L, service.count());
    }

    @Test
    void shouldUpdateMileage() {
        Vehicle vehicle = createVehicle();

        when(repository.findByIdForUpdate(vehicle.getId()))
                .thenReturn(Optional.of(vehicle));

        when(repository.save(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.updateMileage(
                vehicle.getId(),
                new UpdateMileageRequest(15000L)
        );

        assertEquals(15000L, response.mileage());

        verify(repository).save(vehicle);
    }

    @Test
    void shouldStartTrip() {
        Vehicle vehicle = createVehicle();

        when(repository.findByIdForUpdate(vehicle.getId()))
                .thenReturn(Optional.of(vehicle));

        when(repository.save(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.startTrip(vehicle.getId());

        assertEquals(VehicleStatus.IN_TRANSIT, response.status());

        verify(repository).save(vehicle);
    }

    @Test
    void shouldRejectInvalidOperationWithoutSaving() {
        Vehicle vehicle = createVehicle();

        vehicle.startMaintenance();

        when(repository.findByIdForUpdate(vehicle.getId()))
                .thenReturn(Optional.of(vehicle));

        assertThrows(
                IllegalStateException.class,
                () -> service.startTrip(vehicle.getId())
        );

        verify(repository, never()).save(any(Vehicle.class));
    }
}


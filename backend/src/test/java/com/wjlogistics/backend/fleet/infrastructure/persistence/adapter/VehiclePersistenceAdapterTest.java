package com.wjlogistics.backend.fleet.infrastructure.persistence.adapter;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleRepository;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;

import org.junit.jupiter.api.Test;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.util.UUID;
import com.wjlogistics.backend.fleet.application.VehicleService;
import com.wjlogistics.backend.fleet.application.exception.VehicleNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@Transactional
class VehiclePersistenceAdapterTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine")
                    .withDatabaseName("wjlogistics_adapter_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    @Autowired
    private VehicleRepository repository;

    private Vehicle createVehicle(
            String plate,
            VehicleType type
    ) {
        return new Vehicle(
                plate,
                "Volvo",
                "FH 540",
                2024,
                type,
                new BigDecimal("25000"),
                10000L
        );
    }

    @Test
    void shouldFindVehiclesByStatus() {

        Vehicle available =
                createVehicle("ADT1A23", VehicleType.TRUCK);

        Vehicle inTransit =
                createVehicle("ADT2B34", VehicleType.TRUCK);

        inTransit.startTrip();

        repository.save(available);
        repository.save(inTransit);

        List<Vehicle> result =
                repository.findByStatus(VehicleStatus.IN_TRANSIT);

        assertEquals(1, result.size());
        assertEquals(inTransit.getId(), result.getFirst().getId());
        assertEquals(
                VehicleStatus.IN_TRANSIT,
                result.getFirst().getStatus()
        );
    }

    @Test
    void shouldReturnEmptyListForUnknownStatusResults() {

        repository.save(
                createVehicle("ADT3C45", VehicleType.TRUCK)
        );

        assertTrue(
                repository.findByStatus(VehicleStatus.INACTIVE)
                        .isEmpty()
        );
    }

    @Test
    void shouldFindVehiclesByType() {

        Vehicle truck =
                createVehicle("ADT4D56", VehicleType.TRUCK);

        Vehicle van =
                createVehicle("ADT5E67", VehicleType.VAN);

        repository.save(truck);
        repository.save(van);

        List<Vehicle> result =
                repository.findByType(VehicleType.VAN);

        assertEquals(1, result.size());
        assertEquals(van.getId(), result.getFirst().getId());
        assertEquals(
                VehicleType.VAN,
                result.getFirst().getType()
        );
    }

    @Test
    void shouldReturnEmptyListForUnknownTypeResults() {

        repository.save(
                createVehicle("ADT6F78", VehicleType.TRUCK)
        );

        assertTrue(
                repository.findByType(VehicleType.MOTORCYCLE)
                        .isEmpty()
        );
    }

    @Test
    void shouldCountPersistedVehicles() {

        long initialCount = repository.count();

        repository.save(
                createVehicle("ADT7G89", VehicleType.TRUCK)
        );

        repository.save(
                createVehicle("ADT8H90", VehicleType.VAN)
        );

        assertEquals(
                initialCount + 2,
                repository.count()
        );
    }

    @Test
    void shouldNormalizeLicensePlateDuringLookup() {

        Vehicle vehicle =
                createVehicle("ADT9I01", VehicleType.TRUCK);

        repository.save(vehicle);

        Vehicle retrieved = repository.findByLicensePlate(
                "  adt9i01  "
        ).orElseThrow();

        assertEquals(vehicle.getId(), retrieved.getId());

        assertTrue(
                repository.existsByLicensePlate("  adt9i01  ")
        );
    }

    @Test
    void shouldRejectNullLicensePlate() {

        InvalidDataAccessApiUsageException exception =
                assertThrows(
                        InvalidDataAccessApiUsageException.class,
                        () -> repository.findByLicensePlate(null)
                );

        IllegalArgumentException cause = assertInstanceOf(
                IllegalArgumentException.class,
                exception.getCause()
        );

        assertEquals(
                "License plate is required",
                cause.getMessage()
        );
    }

    @Test
    void shouldRejectBlankLicensePlate() {

        InvalidDataAccessApiUsageException exception =
                assertThrows(
                        InvalidDataAccessApiUsageException.class,
                        () -> repository.existsByLicensePlate("   ")
                );

        IllegalArgumentException cause = assertInstanceOf(
                IllegalArgumentException.class,
                exception.getCause()
        );

        assertEquals(
                "License plate is required",
                cause.getMessage()
        );
    }


    @Autowired
    private VehicleService service;

    @Test
    void shouldPropagateManufacturerLengthViolation() {

        Vehicle vehicle = new Vehicle(
                "ERR1A23",
                "A".repeat(101),
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000L
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.save(vehicle)
        );
    }

    @Test
    void shouldPropagateModelLengthViolation() {

        Vehicle vehicle = new Vehicle(
                "ERR2B34",
                "Volvo",
                "M".repeat(101),
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                10000L
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.save(vehicle)
        );
    }

    @Test
    void shouldRejectOperationForNonexistentVehicle() {

        UUID id = UUID.randomUUID();

        VehicleNotFoundException exception = assertThrows(
                VehicleNotFoundException.class,
                () -> service.startTrip(id)
        );

        assertEquals(
                "Vehicle not found: " + id,
                exception.getMessage()
        );
    }

}


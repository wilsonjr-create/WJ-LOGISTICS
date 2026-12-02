package com.wjlogistics.backend.fleet.infrastructure.persistence.mapper;

import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.infrastructure.persistence.entity.VehicleJpaEntity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class VehicleMapperTest {

    private static final UUID ID = UUID.randomUUID();

    private static final Instant CREATED_AT =
            Instant.parse("2025-01-10T10:00:00Z");

    private static final Instant UPDATED_AT =
            Instant.parse("2025-02-15T14:30:00Z");

    private Vehicle createVehicle(VehicleStatus status) {
        return Vehicle.restore(
                ID,
                "WJL1A23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                45000L,
                status,
                CREATED_AT,
                UPDATED_AT
        );
    }

    private VehicleJpaEntity createEntity() {
        return new VehicleJpaEntity(
                ID,
                "WJL1A23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000"),
                45000L,
                VehicleStatus.IN_TRANSIT,
                CREATED_AT,
                UPDATED_AT
        );
    }

    @Test
    void shouldMapDomainToEntity() {

        Vehicle vehicle = createVehicle(
                VehicleStatus.IN_TRANSIT
        );

        VehicleJpaEntity entity =
                VehicleMapper.toEntity(vehicle);

        assertAll(
                () -> assertEquals(ID, entity.getId()),
                () -> assertEquals("WJL1A23", entity.getLicensePlate()),
                () -> assertEquals("Volvo", entity.getManufacturer()),
                () -> assertEquals("FH 540", entity.getModel()),
                () -> assertEquals(2024, entity.getManufacturingYear()),
                () -> assertEquals(VehicleType.TRUCK, entity.getType()),
                () -> assertEquals(new BigDecimal("25000"), entity.getLoadCapacityKg()),
                () -> assertEquals(45000L, entity.getMileage()),
                () -> assertEquals(VehicleStatus.IN_TRANSIT, entity.getStatus()),
                () -> assertEquals(CREATED_AT, entity.getCreatedAt()),
                () -> assertEquals(UPDATED_AT, entity.getUpdatedAt())
        );
    }

    @Test
    void shouldMapEntityToDomain() {

        VehicleJpaEntity entity = createEntity();

        Vehicle vehicle = VehicleMapper.toDomain(entity);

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

    @ParameterizedTest
    @EnumSource(VehicleStatus.class)
    void shouldPreserveEveryVehicleStatus(
            VehicleStatus status
    ) {
        Vehicle original = createVehicle(status);

        VehicleJpaEntity entity =
                VehicleMapper.toEntity(original);

        Vehicle restored =
                VehicleMapper.toDomain(entity);

        assertEquals(status, entity.getStatus());
        assertEquals(status, restored.getStatus());
    }

    @Test
    void shouldPreserveAllPropertiesAfterRoundTrip() {

        Vehicle original = createVehicle(
                VehicleStatus.IN_MAINTENANCE
        );

        Vehicle restored = VehicleMapper.toDomain(
                VehicleMapper.toEntity(original)
        );

        assertAll(
                () -> assertNotSame(original, restored),
                () -> assertEquals(original.getId(), restored.getId()),
                () -> assertEquals(original.getLicensePlate(), restored.getLicensePlate()),
                () -> assertEquals(original.getManufacturer(), restored.getManufacturer()),
                () -> assertEquals(original.getModel(), restored.getModel()),
                () -> assertEquals(original.getManufacturingYear(), restored.getManufacturingYear()),
                () -> assertEquals(original.getType(), restored.getType()),
                () -> assertEquals(original.getLoadCapacityKg(), restored.getLoadCapacityKg()),
                () -> assertEquals(original.getMileage(), restored.getMileage()),
                () -> assertEquals(original.getStatus(), restored.getStatus()),
                () -> assertEquals(original.getCreatedAt(), restored.getCreatedAt()),
                () -> assertEquals(original.getUpdatedAt(), restored.getUpdatedAt())
        );
    }

    @Test
    void shouldRejectNullDomain() {
        assertThrows(
                NullPointerException.class,
                () -> VehicleMapper.toEntity(null)
        );
    }

    @Test
    void shouldRejectNullEntity() {
        assertThrows(
                NullPointerException.class,
                () -> VehicleMapper.toDomain(null)
        );
    }
}

package com.wjlogistics.backend.fleet.infrastructure.persistence.entity;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.infrastructure.persistence.mapper.VehicleMapper;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Transactional;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@Transactional
class VehicleJpaEntityTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_jpa_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void shouldPersistAndRetrieveVehicle() {

        UUID id = UUID.randomUUID();

        Instant createdAt =
                Instant.parse("2025-01-10T10:00:00Z");

        Instant updatedAt =
                Instant.parse("2025-02-15T14:30:00Z");

        Vehicle original = Vehicle.restore(
                id,
                "JPA1A23",
                "Volvo",
                "FH 540",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("25000.75"),
                45000L,
                VehicleStatus.IN_TRANSIT,
                createdAt,
                updatedAt
        );

        VehicleJpaEntity entity =
                VehicleMapper.toEntity(original);

        entityManager.persist(entity);
        entityManager.flush();
        entityManager.clear();

        VehicleJpaEntity retrieved =
                entityManager.find(
                        VehicleJpaEntity.class,
                        id
                );

        assertNotNull(retrieved);
        assertNotSame(entity, retrieved);

        Vehicle restored =
                VehicleMapper.toDomain(retrieved);

        assertAll(
                () -> assertEquals(id, restored.getId()),
                () -> assertEquals("JPA1A23", restored.getLicensePlate()),
                () -> assertEquals("Volvo", restored.getManufacturer()),
                () -> assertEquals("FH 540", restored.getModel()),
                () -> assertEquals(2024, restored.getManufacturingYear()),
                () -> assertEquals(VehicleType.TRUCK, restored.getType()),
                () -> assertEquals(0, new BigDecimal("25000.75").compareTo(restored.getLoadCapacityKg())),
                () -> assertEquals(45000L, restored.getMileage()),
                () -> assertEquals(VehicleStatus.IN_TRANSIT, restored.getStatus()),
                () -> assertEquals(createdAt, restored.getCreatedAt()),
                () -> assertEquals(updatedAt, restored.getUpdatedAt())
        );
    }


    @Test
    void shouldUpdateExistingVehicle() {

        Vehicle original = new Vehicle(
                "JPA2B34",
                "Scania",
                "R 450",
                2024,
                VehicleType.TRUCK,
                new BigDecimal("28000.50"),
                50000L
        );

        UUID id = original.getId();

        entityManager.persist(VehicleMapper.toEntity(original));
        entityManager.flush();
        entityManager.clear();

        VehicleJpaEntity existing =
                entityManager.find(VehicleJpaEntity.class, id);

        assertNotNull(existing);

        Vehicle vehicle = VehicleMapper.toDomain(existing);

        Instant originalCreatedAt = vehicle.getCreatedAt();
        Instant previousUpdatedAt = vehicle.getUpdatedAt();

        vehicle.startTrip();
        vehicle.updateMileage(52500L);

        entityManager.merge(VehicleMapper.toEntity(vehicle));
        entityManager.flush();
        entityManager.clear();

        VehicleJpaEntity updated =
                entityManager.find(VehicleJpaEntity.class, id);

        assertNotNull(updated);

        Vehicle restored = VehicleMapper.toDomain(updated);

        assertAll(
                () -> assertEquals(id, restored.getId()),
                () -> assertEquals("JPA2B34", restored.getLicensePlate()),
                () -> assertEquals(52500L, restored.getMileage()),
                () -> assertEquals(VehicleStatus.IN_TRANSIT, restored.getStatus()),
                () -> assertEquals(originalCreatedAt, restored.getCreatedAt()),
                () -> assertFalse(restored.getUpdatedAt().isBefore(previousUpdatedAt)),
                () -> assertEquals(0, new BigDecimal("28000.50").compareTo(restored.getLoadCapacityKg()))
        );

        Long count = entityManager.createQuery(
                "SELECT COUNT(v) FROM VehicleJpaEntity v WHERE v.id = :id",
                Long.class
        ).setParameter("id", id).getSingleResult();

        assertEquals(1L, count.longValue());
    }
}

package com.wjlogistics.backend.fleet.infrastructure.persistence.repository;

import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.infrastructure.persistence.entity.VehicleJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleJpaRepository
        extends JpaRepository<VehicleJpaEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM VehicleJpaEntity v WHERE v.id = :id")
    Optional<VehicleJpaEntity> findByIdForUpdate(
            @Param("id") UUID id
    );

    @Query(value = """
            SELECT EXISTS (
                SELECT 1 FROM dispatches
                WHERE vehicle_id = :id
                AND status IN ('PLANNED', 'IN_TRANSIT')
            )
            """, nativeQuery = true)
    boolean hasActiveDispatch(@Param("id") UUID id);

    Optional<VehicleJpaEntity> findByLicensePlate(
            String licensePlate
    );

    List<VehicleJpaEntity> findByStatus(
            VehicleStatus status
    );

    List<VehicleJpaEntity> findByType(
            VehicleType type
    );

    boolean existsByLicensePlate(
            String licensePlate
    );
}

package com.wjlogistics.backend.fleet.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository {

    Vehicle save(Vehicle vehicle);

    Optional<Vehicle> findById(UUID id);

    Optional<Vehicle> findByIdForUpdate(UUID id);

    Optional<Vehicle> findByLicensePlate(String licensePlate);

    List<Vehicle> findAll();

    List<Vehicle> findByStatus(VehicleStatus status);

    List<Vehicle> findByType(VehicleType type);

    boolean existsByLicensePlate(String licensePlate);

    long count();
}

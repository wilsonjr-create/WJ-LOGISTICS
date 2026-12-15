package com.wjlogistics.backend.fleet.infrastructure.persistence.adapter;

import com.wjlogistics.backend.fleet.application.exception.DuplicateLicensePlateException;
import com.wjlogistics.backend.fleet.domain.Vehicle;
import com.wjlogistics.backend.fleet.domain.VehicleRepository;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import com.wjlogistics.backend.fleet.infrastructure.persistence.mapper.VehicleMapper;
import com.wjlogistics.backend.fleet.infrastructure.persistence.repository.VehicleJpaRepository;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Repository
public class VehiclePersistenceAdapter implements VehicleRepository {

    private static final String LICENSE_PLATE_CONSTRAINT =
            "uk_vehicles_license_plate";

    private final VehicleJpaRepository repository;

    public VehiclePersistenceAdapter(
            VehicleJpaRepository repository
    ) {
        this.repository = Objects.requireNonNull(repository);
    }

    @Override
    public Vehicle save(Vehicle vehicle) {

        try {
            return VehicleMapper.toDomain(
                    repository.saveAndFlush(
                            VehicleMapper.toEntity(vehicle)
                    )
            );

        } catch (DataIntegrityViolationException exception) {

            if (isDuplicateLicensePlate(exception)) {

                DuplicateLicensePlateException duplicate =
                        new DuplicateLicensePlateException(
                                vehicle.getLicensePlate()
                        );

                duplicate.initCause(exception);

                throw duplicate;
            }

            throw exception;
        }
    }

    @Override
    public Optional<Vehicle> findById(UUID id) {
        return repository.findById(id)
                .map(VehicleMapper::toDomain);
    }

    @Override
    public Optional<Vehicle> findByIdForUpdate(UUID id) {
        var vehicle = repository.findByIdForUpdate(id);

        if (vehicle.isPresent() && repository.hasActiveDispatch(id)) {
            throw new com.wjlogistics.backend.shared.exception.ResourceReservedException();
        }

        return vehicle.map(VehicleMapper::toDomain);
    }

    @Override
    public Optional<Vehicle> findByLicensePlate(String licensePlate) {
        return repository.findByLicensePlate(
                normalizeLicensePlate(licensePlate)
        ).map(VehicleMapper::toDomain);
    }

    @Override
    public List<Vehicle> findAll() {
        return repository.findAll()
                .stream()
                .map(VehicleMapper::toDomain)
                .toList();
    }

    @Override
    public List<Vehicle> findByStatus(VehicleStatus status) {
        return repository.findByStatus(status)
                .stream()
                .map(VehicleMapper::toDomain)
                .toList();
    }

    @Override
    public List<Vehicle> findByType(VehicleType type) {
        return repository.findByType(type)
                .stream()
                .map(VehicleMapper::toDomain)
                .toList();
    }

    @Override
    public boolean existsByLicensePlate(String licensePlate) {
        return repository.existsByLicensePlate(
                normalizeLicensePlate(licensePlate)
        );
    }

    @Override
    public long count() {
        return repository.count();
    }

    private String normalizeLicensePlate(String licensePlate) {

        if (licensePlate == null || licensePlate.isBlank()) {
            throw new IllegalArgumentException(
                    "License plate is required"
            );
        }

        return licensePlate.trim().toUpperCase(Locale.ROOT);
    }

    private boolean isDuplicateLicensePlate(Throwable exception) {

        Throwable cause = exception;

        while (cause != null) {

            if (cause instanceof ConstraintViolationException violation) {

                if (LICENSE_PLATE_CONSTRAINT.equalsIgnoreCase(
                        violation.getConstraintName()
                ) && "23505".equals(violation.getSQLState())) {

                    return true;
                }
            }

            cause = cause.getCause();
        }

        return false;
    }
}

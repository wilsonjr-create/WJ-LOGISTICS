package com.wjlogistics.backend.fleet.application;

import com.wjlogistics.backend.fleet.application.dto.*;
import com.wjlogistics.backend.fleet.application.exception.*;
import com.wjlogistics.backend.fleet.domain.*;

import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

@Transactional
public class VehicleService {

    private final VehicleRepository repository;

    public VehicleService(VehicleRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public VehicleResponse create(CreateVehicleRequest request) {

        String plate = request.licensePlate()
                .trim()
                .toUpperCase(Locale.ROOT);

        if (repository.existsByLicensePlate(plate)) {
            throw new DuplicateLicensePlateException(plate);
        }

        Vehicle vehicle = new Vehicle(
                plate,
                request.manufacturer(),
                request.model(),
                request.manufacturingYear(),
                request.type(),
                request.loadCapacityKg(),
                request.mileage()
        );

        return VehicleResponse.from(repository.save(vehicle));
    }

    @Transactional(readOnly = true)
    public VehicleResponse findById(UUID id) {
        return VehicleResponse.from(requireVehicle(id));
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> findAll() {
        return repository.findAll()
                .stream()
                .map(VehicleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> findByStatus(VehicleStatus status) {
        return repository.findByStatus(status)
                .stream()
                .map(VehicleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<VehicleResponse> findByType(VehicleType type) {
        return repository.findByType(type)
                .stream()
                .map(VehicleResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long count() {
        return repository.count();
    }

    public VehicleResponse updateMileage(
            UUID id, UpdateMileageRequest request
    ) {
        return execute(
                id,
                vehicle -> vehicle.updateMileage(request.mileage())
        );
    }

    public VehicleResponse startTrip(UUID id) {
        return execute(id, Vehicle::startTrip);
    }

    public VehicleResponse finishTrip(UUID id) {
        return execute(id, Vehicle::finishTrip);
    }

    public VehicleResponse startMaintenance(UUID id) {
        return execute(id, Vehicle::startMaintenance);
    }

    public VehicleResponse finishMaintenance(UUID id) {
        return execute(id, Vehicle::finishMaintenance);
    }

    public VehicleResponse markOutOfService(UUID id) {
        return execute(id, Vehicle::markOutOfService);
    }

    public VehicleResponse restoreService(UUID id) {
        return execute(id, Vehicle::restoreService);
    }

    public VehicleResponse deactivate(UUID id) {
        return execute(id, Vehicle::deactivate);
    }

    public VehicleResponse reactivate(UUID id) {
        return execute(id, Vehicle::reactivate);
    }

    private Vehicle requireVehicle(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new VehicleNotFoundException(id));
    }

    private VehicleResponse execute(
            UUID id, Consumer<Vehicle> operation
    ) {
        Vehicle vehicle = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new VehicleNotFoundException(id));

        operation.accept(vehicle);

        return VehicleResponse.from(repository.save(vehicle));
    }
}



package com.wjlogistics.backend.fleet.api;

import com.wjlogistics.backend.fleet.application.VehicleService;
import com.wjlogistics.backend.fleet.application.dto.CreateVehicleRequest;
import com.wjlogistics.backend.fleet.application.dto.VehicleResponse;
import com.wjlogistics.backend.fleet.application.dto.UpdateMileageRequest;
import com.wjlogistics.backend.fleet.domain.VehicleStatus;
import com.wjlogistics.backend.fleet.domain.VehicleType;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private final VehicleService service;

    public VehicleController(VehicleService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<VehicleResponse> create(
            @Valid @RequestBody CreateVehicleRequest request) {

        VehicleResponse vehicle = service.create(request);

        URI location = URI.create(
                "/api/v1/vehicles/" + vehicle.id()
        );

        return ResponseEntity.created(location).body(vehicle);
    }

    @GetMapping
    public ResponseEntity<List<VehicleResponse>> findAll(
            @RequestParam(name = "status", required = false)
            VehicleStatus status,
            @RequestParam(name = "type", required = false)
            VehicleType type) {

        List<VehicleResponse> vehicles;

        if (status != null && type != null) {
            vehicles = service.findByStatus(status)
                    .stream()
                    .filter(vehicle -> vehicle.type() == type)
                    .toList();
        } else if (status != null) {
            vehicles = service.findByStatus(status);
        } else if (type != null) {
            vehicles = service.findByType(type);
        } else {
            vehicles = service.findAll();
        }

        return ResponseEntity.ok(vehicles);
    }

    @GetMapping("/{id}")
    public ResponseEntity<VehicleResponse> findById(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.findById(id));
    }

    @GetMapping("/count")
    public ResponseEntity<Map<String, Long>> count() {
        return ResponseEntity.ok(
                Map.of("total", service.count())
        );
    }

    @PatchMapping("/{id}/mileage")
    public ResponseEntity<VehicleResponse> updateMileage(
            @PathVariable("id") UUID id,
            @Valid @RequestBody UpdateMileageRequest request) {

        return ResponseEntity.ok(
                service.updateMileage(id, request)
        );
    }

    @PatchMapping("/{id}/start-trip")
    public ResponseEntity<VehicleResponse> startTrip(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.startTrip(id));
    }

    @PatchMapping("/{id}/finish-trip")
    public ResponseEntity<VehicleResponse> finishTrip(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.finishTrip(id));
    }

    @PatchMapping("/{id}/start-maintenance")
    public ResponseEntity<VehicleResponse> startMaintenance(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.startMaintenance(id));
    }

    @PatchMapping("/{id}/finish-maintenance")
    public ResponseEntity<VehicleResponse> finishMaintenance(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.finishMaintenance(id));
    }

    @PatchMapping("/{id}/mark-out-of-service")
    public ResponseEntity<VehicleResponse> markOutOfService(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.markOutOfService(id));
    }

    @PatchMapping("/{id}/restore-service")
    public ResponseEntity<VehicleResponse> restoreService(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.restoreService(id));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<VehicleResponse> deactivate(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.deactivate(id));
    }

    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<VehicleResponse> reactivate(
            @PathVariable("id") UUID id) {

        return ResponseEntity.ok(service.reactivate(id));
    }
}


package com.wjlogistics.backend.cargo;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cargo")
public class CargoController {

    private final CargoRepository repository;
    private final CargoService service;

    public CargoController(CargoRepository repository, CargoService service) {
        this.repository = repository;
        this.service = service;
    }

    public record StatusUpdate(@NotNull Cargo.Status status) {}

    @PostMapping
    public ResponseEntity<Cargo> create(
            @Valid @RequestBody CargoRegistration request
    ) {
        return switch (service.register(request)) {
            case CargoService.Created created -> ResponseEntity
                    .created(URI.create("/api/v1/cargo/" + created.cargo().id()))
                    .body(created.cargo());

            case CargoService.Rejected rejected -> ResponseEntity.status(
                    rejected == CargoService.Rejected.CUSTOMER_NOT_FOUND
                            ? HttpStatus.NOT_FOUND
                            : HttpStatus.CONFLICT
            ).build();
        };
    }

    @GetMapping
    public List<Cargo> findAll() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Cargo> findById(@PathVariable UUID id) {
        return ResponseEntity.of(repository.findById(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Cargo> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody StatusUpdate request
    ) {
        if (request.status() == Cargo.Status.DELIVERED) {
            return ResponseEntity.badRequest().build();
        }

        var updated = repository.updateStatus(id, request.status());

        if (updated.isPresent()) {
            return ResponseEntity.ok(updated.get());
        }

        if (repository.findById(id).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        return ResponseEntity.notFound().build();
    }
}

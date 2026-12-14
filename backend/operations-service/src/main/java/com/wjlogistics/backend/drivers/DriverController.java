package com.wjlogistics.backend.drivers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverController {

    private final DriverRepository repository;

    public DriverController(DriverRepository repository) {
        this.repository = repository;
    }

    public record Registration(
            @NotBlank
            @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9-]{0,29}")
            String employeeCode,

            @NotBlank @Size(max = 150)
            String fullName,

            @NotNull
            Driver.LicenseCategory licenseCategory,

            @NotNull @FutureOrPresent
            LocalDate licenseExpiresOn
    ) {}

    public record StatusUpdate(
            @NotNull Driver.Status status
    ) {}

    @PostMapping
    public ResponseEntity<Driver> create(
            @Valid @RequestBody Registration request
    ) {
        return repository.create(
                request.employeeCode(),
                request.fullName(),
                request.licenseCategory(),
                request.licenseExpiresOn()
        ).map(driver -> ResponseEntity
                .created(URI.create("/api/v1/drivers/" + driver.id()))
                .body(driver))
         .orElseGet(() -> ResponseEntity.status(HttpStatus.CONFLICT).build());
    }

    @GetMapping
    public List<Driver> findAll() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Driver> findById(
            @PathVariable("id") UUID id
    ) {
        return ResponseEntity.of(repository.findById(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Driver> updateStatus(
            @PathVariable("id") UUID id,
            @Valid @RequestBody StatusUpdate request
    ) {
        return ResponseEntity.of(
                repository.updateStatus(id, request.status())
        );
    }
}
package com.wjlogistics.backend.customers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

    private final CustomerRepository repository;

    public CustomerController(CustomerRepository repository) {
        this.repository = repository;
    }

    public record Registration(
            @NotBlank
            @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9-]{0,29}")
            String customerCode,

            @NotBlank @Size(max = 150)
            String companyName,

            @NotBlank @Size(max = 100)
            String city,

            @NotBlank @Pattern(regexp = "[A-Za-z]{2}")
            String countryCode
    ) {}

    public record StatusUpdate(
            @NotNull Customer.Status status
    ) {}

    @PostMapping
    public ResponseEntity<Customer> create(
            @Valid @RequestBody Registration request
    ) {
        return repository.create(
                request.customerCode(),
                request.companyName(),
                request.city(),
                request.countryCode()
        ).map(customer -> ResponseEntity
                .created(URI.create("/api/v1/customers/" + customer.id()))
                .body(customer))
         .orElseGet(() -> ResponseEntity.status(HttpStatus.CONFLICT).build());
    }

    @GetMapping
    public List<Customer> findAll() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Customer> findById(@PathVariable UUID id) {
        return ResponseEntity.of(repository.findById(id));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Customer> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody StatusUpdate request
    ) {
        return ResponseEntity.of(
                repository.updateStatus(id, request.status())
        );
    }
}

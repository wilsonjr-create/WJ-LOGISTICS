package com.wjlogistics.backend.dispatch;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/dispatches")
public class DispatchController {

    private final DispatchService service;

    public DispatchController(DispatchService service) {
        this.service = service;
    }

    public record Completion(
            @NotNull @PositiveOrZero Long mileage
    ) {}

    @PostMapping
    public ResponseEntity<Dispatch> plan(
            @Valid @RequestBody DispatchRegistration request
    ) {
        Dispatch dispatch = service.plan(request);

        return ResponseEntity
                .created(URI.create("/api/v1/dispatches/" + dispatch.id()))
                .body(dispatch);
    }

    @GetMapping
    public List<Dispatch> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public Dispatch findById(@PathVariable UUID id) {
        return service.findById(id);
    }

    @PatchMapping("/{id}/start")
    public Dispatch start(@PathVariable UUID id) {
        return service.start(id);
    }

    @PatchMapping("/{id}/complete")
    public Dispatch complete(
            @PathVariable UUID id,
            @Valid @RequestBody Completion request
    ) {
        return service.complete(id, request.mileage());
    }

    @PatchMapping("/{id}/cancel")
    public Dispatch cancel(@PathVariable UUID id) {
        return service.cancel(id);
    }
}

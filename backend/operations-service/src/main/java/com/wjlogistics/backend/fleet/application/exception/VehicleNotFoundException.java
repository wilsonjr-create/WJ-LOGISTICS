package com.wjlogistics.backend.fleet.application.exception;

import java.util.UUID;

public class VehicleNotFoundException extends RuntimeException {

    public VehicleNotFoundException(UUID id) {
        super("Vehicle not found: " + id);
    }
}

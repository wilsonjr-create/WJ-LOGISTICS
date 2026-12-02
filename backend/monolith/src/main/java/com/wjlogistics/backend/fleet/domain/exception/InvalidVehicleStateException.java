package com.wjlogistics.backend.fleet.domain.exception;

public class InvalidVehicleStateException extends IllegalStateException {

    public InvalidVehicleStateException(String message) {
        super(message);
    }
}

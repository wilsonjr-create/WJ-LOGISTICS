package com.wjlogistics.backend.fleet.domain.exception;

public class InvalidVehicleDataException extends IllegalArgumentException {

    public InvalidVehicleDataException(String message) {
        super(message);
    }
}

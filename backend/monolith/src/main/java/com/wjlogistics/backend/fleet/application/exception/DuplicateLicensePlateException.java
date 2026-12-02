package com.wjlogistics.backend.fleet.application.exception;

public class DuplicateLicensePlateException extends RuntimeException {

    public DuplicateLicensePlateException(String licensePlate) {
        super("License plate already registered: " + licensePlate);
    }
}

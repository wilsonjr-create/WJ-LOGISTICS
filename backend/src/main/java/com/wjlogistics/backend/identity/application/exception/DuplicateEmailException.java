package com.wjlogistics.backend.identity.application.exception;

public class DuplicateEmailException extends RuntimeException {

    public DuplicateEmailException() {
        super("Email address is already registered");
    }
}

package com.wjlogistics.backend.identity.application.exception;

public final class InvalidCredentialsException
        extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}

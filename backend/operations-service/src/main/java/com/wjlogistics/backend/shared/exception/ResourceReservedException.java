package com.wjlogistics.backend.shared.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.CONFLICT)
public class ResourceReservedException extends RuntimeException {

    public ResourceReservedException() {
        super("Resource reserved by an active dispatch.");
    }
}

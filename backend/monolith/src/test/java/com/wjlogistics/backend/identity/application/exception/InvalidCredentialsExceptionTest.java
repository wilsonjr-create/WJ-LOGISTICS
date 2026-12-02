package com.wjlogistics.backend.identity.application.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InvalidCredentialsExceptionTest {

    @Test
    void shouldExposeGenericErrorMessage() {

        var exception = new InvalidCredentialsException();

        assertEquals(
                "Invalid email or password",
                exception.getMessage()
        );
    }

    @Test
    void shouldBeAnUncheckedException() {

        assertInstanceOf(
                RuntimeException.class,
                new InvalidCredentialsException()
        );
    }

    @Test
    void shouldNotExposeUnderlyingCause() {

        var exception = new InvalidCredentialsException();

        assertNull(exception.getCause());
    }

    @Test
    void shouldUseConsistentMessageAcrossInstances() {

        var first = new InvalidCredentialsException();

        var second = new InvalidCredentialsException();

        assertEquals(
                first.getMessage(),
                second.getMessage()
        );
    }

    @Test
    void shouldBeThrowableAndCatchable() {

        var exception = assertThrows(
                InvalidCredentialsException.class,
                () -> {
                    throw new InvalidCredentialsException();
                }
        );

        assertEquals(
                "Invalid email or password",
                exception.getMessage()
        );
    }
}

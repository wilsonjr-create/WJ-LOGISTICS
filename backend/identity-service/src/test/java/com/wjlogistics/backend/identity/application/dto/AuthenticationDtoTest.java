package com.wjlogistics.backend.identity.application.dto;

import com.wjlogistics.backend.identity.domain.UserRole;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AuthenticationDtoTest {

    private static final String EMAIL = "john@wjlogistics.com";

    private static final String PASSWORD = "SecurePassword@2026";

    private static ValidatorFactory factory;

    private static Validator validator;

    @BeforeAll
    static void setUp() {

        factory = Validation.buildDefaultValidatorFactory();

        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {

        factory.close();
    }

    @Test
    void shouldAcceptValidLoginRequest() {

        var request = new LoginRequest(EMAIL, PASSWORD);

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectNullEmail() {

        var request = new LoginRequest(null, PASSWORD);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectBlankEmail() {

        var request = new LoginRequest("   ", PASSWORD);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectInvalidEmail() {

        var request = new LoginRequest("invalid-email", PASSWORD);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectOversizedEmail() {

        var request = new LoginRequest(
                "a".repeat(255) + "@example.com",
                PASSWORD
        );

        assertTrue(
                validator.validate(request).stream()
                        .anyMatch(violation ->
                                violation.getPropertyPath()
                                        .toString().equals("email"))
        );
    }

    @Test
    void shouldRejectNullPassword() {

        var request = new LoginRequest(EMAIL, null);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectBlankPassword() {

        var request = new LoginRequest(EMAIL, "   ");

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectOversizedPassword() {

        var request = new LoginRequest(
                EMAIL,
                "a".repeat(73)
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldAcceptMaximumPasswordLength() {

        var request = new LoginRequest(
                EMAIL,
                "a".repeat(72)
        );

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldAcceptLegacyShortPassword() {

        var request = new LoginRequest(
                EMAIL,
                "legacy123"
        );

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRedactLoginCredentials() {

        var request = new LoginRequest(EMAIL, PASSWORD);

        String result = request.toString();

        assertFalse(result.contains(EMAIL));
        assertFalse(result.contains(PASSWORD));
        assertEquals(
                "LoginRequest[credentials=REDACTED]",
                result
        );
    }

    @Test
    void shouldPreserveAuthenticationResponseFields() {

        UUID userId = UUID.randomUUID();

        var response = new AuthenticationResponse(
                "test-access-token",
                "Bearer",
                900,
                userId,
                "John Smith",
                EMAIL,
                UserRole.MANAGER
        );

        assertAll(
                () -> assertEquals(
                        "test-access-token",
                        response.accessToken()),
                () -> assertEquals(
                        "Bearer",
                        response.tokenType()),
                () -> assertEquals(
                        900L,
                        response.expiresIn()),
                () -> assertEquals(
                        userId,
                        response.userId()),
                () -> assertEquals(
                        "John Smith",
                        response.fullName()),
                () -> assertEquals(
                        EMAIL,
                        response.email()),
                () -> assertEquals(
                        UserRole.MANAGER,
                        response.role())
        );
    }

    @Test
    void shouldRedactAuthenticationResponseToken() {

        var response = new AuthenticationResponse(
                "sensitive-access-token",
                "Bearer",
                900,
                UUID.randomUUID(),
                "John Smith",
                EMAIL,
                UserRole.ADMIN
        );

        String result = response.toString();

        assertFalse(result.contains("sensitive-access-token"));
        assertFalse(result.contains(EMAIL));
        assertFalse(result.contains("John Smith"));

        assertEquals(
                "AuthenticationResponse[token=REDACTED]",
                result
        );
    }
}

package com.wjlogistics.backend.identity.application.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.mockito.ArgumentCaptor;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthenticationTimingGuardTest {

    private static final String DUMMY_HASH =
            "generated-dummy-hash";

    private static final String PASSWORD =
            "Test-password-2026";

    private PasswordService passwordService;

    private AuthenticationTimingGuard timingGuard;

    @BeforeEach
    void setUp() {

        passwordService = mock(PasswordService.class);

        when(passwordService.hash(anyString()))
                .thenReturn(DUMMY_HASH);

        timingGuard = new AuthenticationTimingGuard(
                passwordService
        );
    }

    @Test
    void shouldRejectMissingPasswordService() {

        assertThrows(
                NullPointerException.class,
                () -> new AuthenticationTimingGuard(null)
        );
    }

    @Test
    void shouldGenerateDummyHashDuringInitialization() {

        verify(passwordService, times(1))
                .hash(anyString());
    }

    @Test
    void shouldGenerateUrlSafeRandomPassword() {

        ArgumentCaptor<String> captor =
                ArgumentCaptor.forClass(String.class);

        verify(passwordService).hash(captor.capture());

        String generatedPassword = captor.getValue();

        assertEquals(43, generatedPassword.length());

        assertTrue(
                generatedPassword.matches(
                        "[A-Za-z0-9_-]{43}"
                )
        );

        assertEquals(
                32,
                java.util.Base64.getUrlDecoder()
                        .decode(generatedPassword).length
        );
    }

    @Test
    void shouldGenerateIndependentRandomPasswords() {

        new AuthenticationTimingGuard(passwordService);

        ArgumentCaptor<String> captor =
                ArgumentCaptor.forClass(String.class);

        verify(passwordService, times(2))
                .hash(captor.capture());

        assertNotEquals(
                captor.getAllValues().get(0),
                captor.getAllValues().get(1)
        );
    }

    @Test
    void shouldPerformDummyPasswordVerification() {

        timingGuard.consumeVerificationTime(PASSWORD);

        verify(passwordService)
                .matches(PASSWORD, DUMMY_HASH);
    }

    @Test
    void shouldReuseDummyHashAcrossAttempts() {

        timingGuard.consumeVerificationTime("first-password");

        timingGuard.consumeVerificationTime("second-password");

        verify(passwordService, times(1))
                .hash(anyString());

        verify(passwordService)
                .matches("first-password", DUMMY_HASH);

        verify(passwordService)
                .matches("second-password", DUMMY_HASH);
    }

    @Test
    void shouldIgnoreSuccessfulDummyVerification() {

        when(passwordService.matches(PASSWORD, DUMMY_HASH))
                .thenReturn(true);

        assertDoesNotThrow(
                () -> timingGuard.consumeVerificationTime(PASSWORD)
        );

        verify(passwordService)
                .matches(PASSWORD, DUMMY_HASH);
    }

    @Test
    void shouldIgnoreFailedDummyVerification() {

        when(passwordService.matches(PASSWORD, DUMMY_HASH))
                .thenReturn(false);

        assertDoesNotThrow(
                () -> timingGuard.consumeVerificationTime(PASSWORD)
        );

        verify(passwordService)
                .matches(PASSWORD, DUMMY_HASH);
    }

    @Test
    void shouldSupportRealBcryptVerification() {

        var encoder = spy(new BCryptPasswordEncoder(12));

        var realPasswordService =
                new PasswordService(encoder);

        var realTimingGuard =
                new AuthenticationTimingGuard(realPasswordService);

        assertDoesNotThrow(
                () -> realTimingGuard.consumeVerificationTime(PASSWORD)
        );

        verify(encoder, times(1))
                .matches(eq(PASSWORD), anyString());
    }

    @Test
    void shouldHandleInvalidInputsWithRealPasswordService() {

        var encoder = spy(new BCryptPasswordEncoder(12));

        var realPasswordService =
                new PasswordService(encoder);

        var realTimingGuard =
                new AuthenticationTimingGuard(realPasswordService);

        assertDoesNotThrow(
                () -> realTimingGuard.consumeVerificationTime(null)
        );

        assertDoesNotThrow(
                () -> realTimingGuard.consumeVerificationTime("")
        );

        assertDoesNotThrow(
                () -> realTimingGuard.consumeVerificationTime("   ")
        );

        assertDoesNotThrow(
                () -> realTimingGuard.consumeVerificationTime(
                        "a".repeat(73)
                )
        );

        verify(encoder, never())
                .matches(any(), anyString());
    }
}

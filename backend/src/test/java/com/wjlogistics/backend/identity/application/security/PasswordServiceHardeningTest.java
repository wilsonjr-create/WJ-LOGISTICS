package com.wjlogistics.backend.identity.application.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PasswordServiceHardeningTest {

    private static final String PASSWORD = "SecurePassword@2026";

    private PasswordEncoder encoder;

    private PasswordService service;

    @BeforeEach
    void setUp() {

        encoder = mock(PasswordEncoder.class);

        service = new PasswordService(encoder);
    }

    private String hashWithCost(String cost) {

        return "$2a$" + cost + "$" + "A".repeat(53);
    }

    @ParameterizedTest
    @ValueSource(strings = {"00", "03", "15", "31", "99"})
    void shouldRejectUnsupportedCostWithoutCallingEncoder(
            String cost
    ) {

        String hash = hashWithCost(cost);

        assertFalse(service.matches(PASSWORD, hash));
        assertFalse(service.needsUpgrade(hash));

        verifyNoInteractions(encoder);
    }

    @ParameterizedTest
    @ValueSource(strings = {"04", "10", "12", "14"})
    void shouldAcceptSupportedCost(String cost) {

        String hash = hashWithCost(cost);

        when(encoder.matches(PASSWORD, hash))
                .thenReturn(true);

        assertTrue(service.matches(PASSWORD, hash));

        verify(encoder).matches(PASSWORD, hash);
    }

    @Test
    void shouldRejectUnsupportedBCryptVersion() {

        String hash = "$2x$12$" + "A".repeat(53);

        assertFalse(service.matches(PASSWORD, hash));
        assertFalse(service.needsUpgrade(hash));

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldRejectInvalidHashCharacters() {

        String hash = "$2a$12$" + "!".repeat(53);

        assertFalse(service.matches(PASSWORD, hash));
        assertFalse(service.needsUpgrade(hash));

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldRejectIncorrectHashLength() {

        String hash = hashWithCost("12") + "A";

        assertFalse(service.matches(PASSWORD, hash));
        assertFalse(service.needsUpgrade(hash));

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldHandleEncoderMatchingException() {

        String hash = hashWithCost("12");

        when(encoder.matches(PASSWORD, hash))
                .thenThrow(new IllegalArgumentException(
                        "Invalid BCrypt hash"));

        assertFalse(service.matches(PASSWORD, hash));
    }

    @Test
    void shouldHandleEncoderUpgradeException() {

        String hash = hashWithCost("12");

        when(encoder.upgradeEncoding(hash))
                .thenThrow(new IllegalArgumentException(
                        "Invalid BCrypt hash"));

        assertFalse(service.needsUpgrade(hash));
    }

    @Test
    void shouldRejectNullGeneratedHash() {

        when(encoder.encode(PASSWORD))
                .thenReturn(null);

        assertThrows(
                IllegalStateException.class,
                () -> service.hash(PASSWORD)
        );
    }

    @Test
    void shouldRejectMalformedGeneratedHash() {

        when(encoder.encode(PASSWORD))
                .thenReturn("invalid-hash");

        assertThrows(
                IllegalStateException.class,
                () -> service.hash(PASSWORD)
        );
    }

    @Test
    void shouldRejectGeneratedHashWithExcessiveCost() {

        when(encoder.encode(PASSWORD))
                .thenReturn(hashWithCost("31"));

        assertThrows(
                IllegalStateException.class,
                () -> service.hash(PASSWORD)
        );
    }

    @Test
    void shouldNotEncodeInvalidPassword() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash("short")
        );

        verifyNoInteractions(encoder);
    }

    @Test
    void shouldNotVerifyOversizedPassword() {

        assertFalse(
                service.matches(
                        "a".repeat(73),
                        hashWithCost("12")
                )
        );

        verifyNoInteractions(encoder);
    }
}

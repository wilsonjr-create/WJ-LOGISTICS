package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.shared.security.PasswordEncoderConfiguration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

class PasswordServiceTest {

    private static final String PASSWORD = "SecurePassword@2026";

    private PasswordService service;

    @BeforeEach
    void setUp() {

        service = new PasswordService(
                new PasswordEncoderConfiguration()
                        .passwordEncoder()
        );
    }

    @Test
    void shouldRejectNullEncoder() {

        assertThrows(
                NullPointerException.class,
                () -> new PasswordService(null)
        );
    }

    @Test
    void shouldHashValidPassword() {

        String hash = service.hash(PASSWORD);

        assertNotNull(hash);
        assertNotEquals(PASSWORD, hash);
        assertEquals(60, hash.length());
        assertTrue(hash.startsWith("$2a$12$"));
    }

    @Test
    void shouldRejectNullPasswordDuringHashing() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash(null)
        );
    }

    @Test
    void shouldRejectShortPasswordDuringHashing() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash("short")
        );
    }

    @Test
    void shouldRejectOversizedPasswordDuringHashing() {

        assertThrows(
                IllegalArgumentException.class,
                () -> service.hash("a".repeat(73))
        );
    }

    @Test
    void shouldMatchCorrectPassword() {

        String hash = service.hash(PASSWORD);

        assertTrue(service.matches(PASSWORD, hash));
    }

    @Test
    void shouldRejectIncorrectPassword() {

        String hash = service.hash(PASSWORD);

        assertFalse(
                service.matches("WrongPassword@2026", hash)
        );
    }

    @Test
    void shouldGenerateUniqueHashes() {

        String first = service.hash(PASSWORD);
        String second = service.hash(PASSWORD);

        assertNotEquals(first, second);
    }

    @Test
    void shouldRejectNullAuthenticationPassword() {

        String hash = service.hash(PASSWORD);

        assertFalse(service.matches(null, hash));
    }

    @Test
    void shouldRejectBlankAuthenticationPassword() {

        String hash = service.hash(PASSWORD);

        assertFalse(service.matches("   ", hash));
    }

    @Test
    void shouldRejectOversizedAuthenticationPassword() {

        String password = "a".repeat(72);

        String hash = service.hash(password);

        assertFalse(
                service.matches(password + "b", hash)
        );
    }

    @Test
    void shouldRejectOversizedUnicodeAuthenticationPassword() {

        String password = "\u00E9".repeat(36);

        String hash = service.hash(password);

        assertFalse(
                service.matches(password + "\u00E9", hash)
        );
    }

    @Test
    void shouldRejectMalformedUnicodeAuthenticationPassword() {

        String hash = service.hash(PASSWORD);

        assertFalse(
                service.matches(PASSWORD + "\uD800", hash)
        );
    }

    @Test
    void shouldRejectNullHash() {

        assertFalse(service.matches(PASSWORD, null));
    }

    @Test
    void shouldRejectBlankHash() {

        assertFalse(service.matches(PASSWORD, "   "));
    }

    @Test
    void shouldRejectMalformedHash() {

        assertFalse(
                service.matches(PASSWORD, "invalid-hash")
        );
    }

    @Test
    void shouldAuthenticateLegacyShortPassword() {

        String legacyPassword = "legacy123";

        String hash = new BCryptPasswordEncoder(10)
                .encode(legacyPassword);

        assertTrue(
                service.matches(legacyPassword, hash)
        );
    }

    @Test
    void shouldRequireUpgradeForWeakerHash() {

        String hash = new BCryptPasswordEncoder(10)
                .encode(PASSWORD);

        assertTrue(service.needsUpgrade(hash));
    }

    @Test
    void shouldNotRequireUpgradeForCurrentHash() {

        String hash = service.hash(PASSWORD);

        assertFalse(service.needsUpgrade(hash));
    }

    @Test
    void shouldRejectInvalidHashesDuringUpgradeCheck() {

        assertAll(
                () -> assertFalse(service.needsUpgrade(null)),
                () -> assertFalse(service.needsUpgrade("")),
                () -> assertFalse(service.needsUpgrade("   ")),
                () -> assertFalse(service.needsUpgrade("invalid-hash"))
        );
    }
}

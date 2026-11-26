package com.wjlogistics.backend.shared.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

class PasswordEncoderConfigurationTest {

    private static final String PASSWORD = "SecurePassword@2026";

    private PasswordEncoder encoder;

    @BeforeEach
    void setUp() {

        encoder = new PasswordEncoderConfiguration()
                .passwordEncoder();
    }

    @Test
    void shouldCreateBCryptPasswordEncoder() {

        assertInstanceOf(
                BCryptPasswordEncoder.class,
                encoder
        );
    }

    @Test
    void shouldEncodePassword() {

        String hash = encoder.encode(PASSWORD);

        assertNotNull(hash);
        assertNotEquals(PASSWORD, hash);
        assertEquals(60, hash.length());
    }

    @Test
    void shouldUseConfiguredCostFactor() {

        String hash = encoder.encode(PASSWORD);

        assertTrue(hash.startsWith("$2a$12$"));
    }

    @Test
    void shouldMatchCorrectPassword() {

        String hash = encoder.encode(PASSWORD);

        assertTrue(encoder.matches(PASSWORD, hash));
    }

    @Test
    void shouldRejectIncorrectPassword() {

        String hash = encoder.encode(PASSWORD);

        assertFalse(
                encoder.matches("WrongPassword@2026", hash)
        );
    }

    @Test
    void shouldGenerateDifferentHashesForSamePassword() {

        String firstHash = encoder.encode(PASSWORD);
        String secondHash = encoder.encode(PASSWORD);

        assertNotEquals(firstHash, secondHash);

        assertTrue(encoder.matches(PASSWORD, firstHash));
        assertTrue(encoder.matches(PASSWORD, secondHash));
    }

    @Test
    void shouldRejectMalformedHash() {

        assertFalse(
                encoder.matches(PASSWORD, "invalid-hash")
        );
    }

    @Test
    void shouldReturnNullForNullPassword() {

        String result = encoder.encode(null);

        assertNull(
                result,
                "BCrypt null input should return null"
        );
    }

    @Test
    void shouldNotRequireUpgradeForCurrentStrength() {

        String hash = encoder.encode(PASSWORD);

        assertFalse(encoder.upgradeEncoding(hash));
    }

    @Test
    void shouldRequireUpgradeForWeakerHash() {

        PasswordEncoder weakerEncoder =
                new BCryptPasswordEncoder(10);

        String weakerHash = weakerEncoder.encode(PASSWORD);

        assertTrue(encoder.upgradeEncoding(weakerHash));
        assertTrue(encoder.matches(PASSWORD, weakerHash));
    }
}


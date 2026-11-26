package com.wjlogistics.backend.identity.domain.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PasswordPolicyTest {

    @Test
    void shouldAcceptValidPassword() {

        assertDoesNotThrow(() ->
                PasswordPolicy.validate("SecurePassword@2026")
        );
    }

    @Test
    void shouldRejectNullPassword() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate(null)
        );
    }

    @Test
    void shouldRejectEmptyPassword() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate("")
        );
    }

    @Test
    void shouldRejectBlankPassword() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate(" ".repeat(20))
        );
    }

    @Test
    void shouldRejectPasswordBelowMinimumLength() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate("a".repeat(14))
        );
    }

    @Test
    void shouldAcceptMinimumLengthPassword() {

        assertDoesNotThrow(() ->
                PasswordPolicy.validate("a".repeat(15))
        );
    }

    @Test
    void shouldAcceptMaximumByteLength() {

        assertDoesNotThrow(() ->
                PasswordPolicy.validate("a".repeat(72))
        );
    }

    @Test
    void shouldRejectPasswordAboveMaximumByteLength() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate("a".repeat(73))
        );
    }

    @Test
    void shouldAcceptUnicodePassword() {

        String password = "\u00E9".repeat(20);

        assertDoesNotThrow(() ->
                PasswordPolicy.validate(password)
        );
    }

    @Test
    void shouldAcceptUnicodeAtMaximumByteLength() {

        String password = "\u00E9".repeat(36);

        assertDoesNotThrow(() ->
                PasswordPolicy.validate(password)
        );
    }

    @Test
    void shouldRejectUnicodeAboveMaximumByteLength() {

        String password = "\u00E9".repeat(37);

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate(password)
        );
    }

    @Test
    void shouldCountSupplementaryUnicodeCharactersCorrectly() {

        String password = "\uD83D\uDE80".repeat(14);

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate(password)
        );
    }

    @Test
    void shouldAcceptSupplementaryUnicodeAtMaximumBytes() {

        String password = "\uD83D\uDE80".repeat(18);

        assertDoesNotThrow(() ->
                PasswordPolicy.validate(password)
        );
    }

    @Test
    void shouldRejectMalformedUnicode() {

        String password = "a".repeat(15) + "\uD800";

        assertThrows(
                IllegalArgumentException.class,
                () -> PasswordPolicy.validate(password)
        );
    }

    @Test
    void shouldAcceptPassphraseWithSpaces() {

        assertDoesNotThrow(() ->
                PasswordPolicy.validate(
                        "a long secure passphrase"
                )
        );
    }

    @Test
    void shouldNotRequireUppercaseNumbersOrSymbols() {

        assertDoesNotThrow(() ->
                PasswordPolicy.validate(
                        "correcthorsebatterystaple"
                )
        );
    }
}

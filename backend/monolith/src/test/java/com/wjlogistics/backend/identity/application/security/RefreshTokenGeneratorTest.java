package com.wjlogistics.backend.identity.application.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RefreshTokenGeneratorTest {

    private RefreshTokenGenerator generator;

    @BeforeEach
    void setUp() {

        generator = new RefreshTokenGenerator();
    }

    @Test
    void shouldGenerate256BitUrlSafeToken() {

        var generated = generator.generate();

        String rawToken = generated.rawToken();

        assertEquals(43, rawToken.length());

        assertTrue(
                rawToken.matches("[A-Za-z0-9_-]{43}")
        );

        byte[] decoded =
                Base64.getUrlDecoder().decode(rawToken);

        assertEquals(32, decoded.length);
    }

    @Test
    void shouldGenerateUniqueTokens() {

        Set<String> generatedTokens = new HashSet<>();

        for (int i = 0; i < 1000; i++) {

            var generated = generator.generate();

            assertTrue(
                    generatedTokens.add(generated.rawToken()),
                    "Duplicate refresh token generated"
            );
        }

        assertEquals(1000, generatedTokens.size());
    }

    @Test
    void shouldGenerateCanonicalSha256Hash() throws Exception {

        var generated = generator.generate();

        String rawToken = generated.rawToken();

        byte[] expectedDigest = MessageDigest
                .getInstance("SHA-256")
                .digest(
                        rawToken.getBytes(
                                StandardCharsets.US_ASCII
                        )
                );

        String expectedHash =
                HexFormat.of().formatHex(expectedDigest);

        assertEquals(
                expectedHash,
                generated.tokenHash()
        );

        assertEquals(64, generated.tokenHash().length());

        assertTrue(
                generated.tokenHash().matches("[a-f0-9]{64}")
        );
    }

    @Test
    void shouldGenerateDeterministicHashForSameToken() {

        String rawToken = generator.generate().rawToken();

        String firstHash = generator.hash(rawToken);

        String secondHash = generator.hash(rawToken);

        assertEquals(firstHash, secondHash);
    }

    @Test
    void shouldGenerateDifferentHashesForDifferentTokens() {

        var first = generator.generate();

        var second = generator.generate();

        assertNotEquals(
                first.tokenHash(),
                second.tokenHash()
        );
    }

    @Test
    void shouldRejectNullRawToken() {

        assertThrows(
                NullPointerException.class,
                () -> generator.hash(null)
        );
    }

    @Test
    void shouldRejectMalformedRawToken() {

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.hash("invalid-token")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> generator.hash("!".repeat(43))
        );
    }

    @Test
    void shouldRedactSecretsFromGeneratedTokenToString() {

        var generated = generator.generate();

        String representation = generated.toString();

        assertTrue(
                representation.contains("rawToken=REDACTED")
        );

        assertTrue(
                representation.contains("tokenHash=REDACTED")
        );

        assertFalse(
                representation.contains(generated.rawToken())
        );

        assertFalse(
                representation.contains(generated.tokenHash())
        );
    }
}

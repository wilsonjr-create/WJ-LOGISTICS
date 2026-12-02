package com.wjlogistics.backend.shared.security.jwt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.nio.file.InvalidPathException;

import static org.junit.jupiter.api.Assertions.*;

class RsaKeyPropertiesTest {

    @TempDir
    Path tempDirectory;

    private String privatePath() {

        return tempDirectory.resolve("private.pem").toString();
    }

    private String publicPath() {

        return tempDirectory.resolve("public.pem").toString();
    }

    @Test
    void shouldAcceptValidAbsolutePaths() {

        assertDoesNotThrow(
                () -> new RsaKeyProperties(
                        privatePath(),
                        publicPath()
                )
        );
    }

    @Test
    void shouldReturnPrivateKeyFile() {

        var properties = new RsaKeyProperties(
                privatePath(),
                publicPath()
        );

        assertEquals(
                Path.of(privatePath()),
                properties.privateKeyFile()
        );
    }

    @Test
    void shouldReturnPublicKeyFile() {

        var properties = new RsaKeyProperties(
                privatePath(),
                publicPath()
        );

        assertEquals(
                Path.of(publicPath()),
                properties.publicKeyFile()
        );
    }

    @Test
    void shouldNormalizePrivateKeyPath() {

        String unnormalized = tempDirectory
                .resolve("keys")
                .resolve("..")
                .resolve("private.pem")
                .toString();

        var properties = new RsaKeyProperties(
                unnormalized,
                publicPath()
        );

        assertEquals(
                Path.of(privatePath()),
                properties.privateKeyFile()
        );
    }

    @Test
    void shouldNormalizePublicKeyPath() {

        String unnormalized = tempDirectory
                .resolve("keys")
                .resolve("..")
                .resolve("public.pem")
                .toString();

        var properties = new RsaKeyProperties(
                privatePath(),
                unnormalized
        );

        assertEquals(
                Path.of(publicPath()),
                properties.publicKeyFile()
        );
    }

    @Test
    void shouldRejectNullPrivateKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        null,
                        publicPath()
                )
        );
    }

    @Test
    void shouldRejectNullPublicKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        null
                )
        );
    }

    @Test
    void shouldRejectEmptyPrivateKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        "",
                        publicPath()
                )
        );
    }

    @Test
    void shouldRejectEmptyPublicKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        ""
                )
        );
    }

    @Test
    void shouldRejectBlankPrivateKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        "   ",
                        publicPath()
                )
        );
    }

    @Test
    void shouldRejectBlankPublicKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        "   "
                )
        );
    }

    @Test
    void shouldRejectRelativePrivateKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        "keys/private.pem",
                        publicPath()
                )
        );
    }

    @Test
    void shouldRejectRelativePublicKeyPath() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        "keys/public.pem"
                )
        );
    }

    @Test
    void shouldRejectIdenticalKeyPaths() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        privatePath()
                )
        );
    }

    @Test
    void shouldRejectEquivalentNormalizedPaths() {

        String equivalent = tempDirectory
                .resolve("keys")
                .resolve("..")
                .resolve("private.pem")
                .toString();

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        equivalent
                )
        );
    }

    @Test
    void shouldRejectInvalidPrivateKeyPath() {

        assertThrows(
                InvalidPathException.class,
                () -> new RsaKeyProperties(
                        privatePath() + '\0',
                        publicPath()
                )
        );
    }

    @Test
    void shouldRejectInvalidPublicKeyPath() {

        assertThrows(
                InvalidPathException.class,
                () -> new RsaKeyProperties(
                        privatePath(),
                        publicPath() + '\0'
                )
        );
    }

    @Test
    void shouldRedactPathsInToString() {

        var properties = new RsaKeyProperties(
                privatePath(),
                publicPath()
        );

        assertEquals(
                "RsaKeyProperties[paths=REDACTED]",
                properties.toString()
        );
    }
}

package com.wjlogistics.backend.shared.security.jwt;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.security.KeyPair;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class PemKeyLoaderTest {

    private static KeyPair primaryKeyPair;

    private static KeyPair secondaryKeyPair;

    @TempDir
    Path tempDirectory;

    private Path privateKeyPath;

    private Path publicKeyPath;

    @BeforeAll
    static void generateKeys() {

        primaryKeyPair = RsaKeyManager.generate();

        secondaryKeyPair = RsaKeyManager.generate();
    }

    @BeforeEach
    void setUp() throws IOException {

        privateKeyPath =
                tempDirectory.resolve("private.pem");

        publicKeyPath =
                tempDirectory.resolve("public.pem");

        writePem(
                privateKeyPath,
                "PRIVATE KEY",
                primaryKeyPair.getPrivate().getEncoded()
        );

        writePem(
                publicKeyPath,
                "PUBLIC KEY",
                primaryKeyPair.getPublic().getEncoded()
        );
    }

    @Test
    void shouldLoadValidPemKeyPair() {

        KeyPair loaded = PemKeyLoader.load(
                privateKeyPath,
                publicKeyPath
        );

        assertArrayEquals(
                primaryKeyPair.getPrivate().getEncoded(),
                loaded.getPrivate().getEncoded()
        );

        assertArrayEquals(
                primaryKeyPair.getPublic().getEncoded(),
                loaded.getPublic().getEncoded()
        );
    }

    @Test
    void shouldAcceptWindowsLineEndings()
            throws IOException {

        String pem = Files.readString(privateKeyPath);

        Files.writeString(
                privateKeyPath,
                pem.replace("\n", "\r\n")
        );

        assertDoesNotThrow(
                () -> PemKeyLoader.load(
                        privateKeyPath,
                        publicKeyPath
                )
        );
    }

    @Test
    void shouldAcceptSurroundingWhitespace()
            throws IOException {

        String pem = Files.readString(privateKeyPath);

        Files.writeString(
                privateKeyPath,
                "\n  " + pem + "\n  "
        );

        assertDoesNotThrow(
                () -> PemKeyLoader.load(
                        privateKeyPath,
                        publicKeyPath
                )
        );
    }

    @Test
    void shouldRejectMissingPrivateKey()
            throws IOException {

        Files.delete(privateKeyPath);

        assertThrows(
                IllegalStateException.class,
                () -> PemKeyLoader.load(
                        privateKeyPath,
                        publicKeyPath
                )
        );
    }

    @Test
    void shouldRejectMissingPublicKey()
            throws IOException {

        Files.delete(publicKeyPath);

        assertThrows(
                IllegalStateException.class,
                () -> PemKeyLoader.load(
                        privateKeyPath,
                        publicKeyPath
                )
        );
    }

    @Test
    void shouldRejectEmptyPrivateKey()
            throws IOException {

        Files.writeString(privateKeyPath, "");

        assertInvalidPem();
    }

    @Test
    void shouldRejectEmptyPublicKey()
            throws IOException {

        Files.writeString(publicKeyPath, "");

        assertInvalidPem();
    }

    @Test
    void shouldRejectOversizedPemFile()
            throws IOException {

        Files.writeString(
                privateKeyPath,
                "A".repeat(16385)
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectIncorrectPrivateKeyHeader()
            throws IOException {

        writePem(
                privateKeyPath,
                "RSA PRIVATE KEY",
                primaryKeyPair.getPrivate().getEncoded()
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectIncorrectPublicKeyHeader()
            throws IOException {

        writePem(
                publicKeyPath,
                "RSA PUBLIC KEY",
                primaryKeyPair.getPublic().getEncoded()
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectEncryptedPrivateKeyFormat()
            throws IOException {

        writePem(
                privateKeyPath,
                "ENCRYPTED PRIVATE KEY",
                primaryKeyPair.getPrivate().getEncoded()
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectInvalidFooter()
            throws IOException {

        Files.writeString(
                privateKeyPath,
                """
                -----BEGIN PRIVATE KEY-----
                YWJj
                -----END PUBLIC KEY-----
                """
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectEmptyPemContent()
            throws IOException {

        Files.writeString(
                privateKeyPath,
                """
                -----BEGIN PRIVATE KEY-----
                -----END PRIVATE KEY-----
                """
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectInvalidBase64Characters()
            throws IOException {

        Files.writeString(
                privateKeyPath,
                """
                -----BEGIN PRIVATE KEY-----
                invalid!@#
                -----END PRIVATE KEY-----
                """
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectMalformedBase64()
            throws IOException {

        Files.writeString(
                privateKeyPath,
                """
                -----BEGIN PRIVATE KEY-----
                A
                -----END PRIVATE KEY-----
                """
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectInvalidDerContent()
            throws IOException {

        writePem(
                privateKeyPath,
                "PRIVATE KEY",
                new byte[]{1, 2, 3}
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectMismatchedPemKeys()
            throws IOException {

        writePem(
                publicKeyPath,
                "PUBLIC KEY",
                secondaryKeyPair.getPublic().getEncoded()
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectSwappedKeyFiles() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PemKeyLoader.load(
                        publicKeyPath,
                        privateKeyPath
                )
        );
    }

    @Test
    void shouldRejectMultiplePemBlocks()
            throws IOException {

        String pem = Files.readString(privateKeyPath);

        Files.writeString(
                privateKeyPath,
                pem + "\n" + pem
        );

        assertInvalidPem();
    }

    @Test
    void shouldRejectNullPrivateKeyPath() {

        assertThrows(
                NullPointerException.class,
                () -> PemKeyLoader.load(
                        null,
                        publicKeyPath
                )
        );
    }

    @Test
    void shouldRejectNullPublicKeyPath() {

        assertThrows(
                NullPointerException.class,
                () -> PemKeyLoader.load(
                        privateKeyPath,
                        null
                )
        );
    }

    private void assertInvalidPem() {

        assertThrows(
                IllegalArgumentException.class,
                () -> PemKeyLoader.load(
                        privateKeyPath,
                        publicKeyPath
                )
        );
    }

    private static void writePem(
            Path path,
            String type,
            byte[] encodedKey
    ) throws IOException {

        String base64 = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(encodedKey);

        String pem =
                "-----BEGIN " + type + "-----\n"
                + base64 + "\n"
                + "-----END " + type + "-----\n";

        Files.writeString(
                path,
                pem,
                StandardCharsets.US_ASCII
        );
    }
}

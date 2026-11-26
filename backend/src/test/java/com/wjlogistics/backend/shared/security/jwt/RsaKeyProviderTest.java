package com.wjlogistics.backend.shared.security.jwt;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;

import java.security.interfaces.RSAPublicKey;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class RsaKeyProviderTest {

    private static KeyPair primaryKeyPair;

    private static KeyPair secondaryKeyPair;

    @TempDir
    Path tempDirectory;

    @BeforeAll
    static void generateKeys() {

        primaryKeyPair = RsaKeyManager.generate();

        secondaryKeyPair = RsaKeyManager.generate();
    }

    @Test
    void shouldCreateProviderFromValidKeyPair() {

        assertDoesNotThrow(
                () -> new RsaKeyProvider(primaryKeyPair)
        );
    }

    @Test
    void shouldProvidePublicKey() {

        var provider =
                new RsaKeyProvider(primaryKeyPair);

        assertEquals(
                primaryKeyPair.getPublic(),
                provider.getPublicKey()
        );
    }

    @Test
    void shouldProvidePrivateKey() {

        var provider =
                new RsaKeyProvider(primaryKeyPair);

        assertEquals(
                primaryKeyPair.getPrivate(),
                provider.getPrivateKey()
        );
    }

    @Test
    void shouldProvideCorrectKeyId() {

        var provider =
                new RsaKeyProvider(primaryKeyPair);

        assertEquals(
                RsaKeyManager.keyId(
                        (RSAPublicKey) primaryKeyPair.getPublic()
                ),
                provider.getKeyId()
        );
    }

    @Test
    void shouldPreserveKeyIdAcrossProviders() {

        var first =
                new RsaKeyProvider(primaryKeyPair);

        var second =
                new RsaKeyProvider(primaryKeyPair);

        assertEquals(
                first.getKeyId(),
                second.getKeyId()
        );
    }

    @Test
    void shouldProvideDifferentKeyIdsForDifferentKeys() {

        var first =
                new RsaKeyProvider(primaryKeyPair);

        var second =
                new RsaKeyProvider(secondaryKeyPair);

        assertNotEquals(
                first.getKeyId(),
                second.getKeyId()
        );
    }

    @Test
    void shouldRejectNullKeyPair() {

        assertThrows(
                NullPointerException.class,
                () -> new RsaKeyProvider(null)
        );
    }

    @Test
    void shouldRejectMismatchedKeyPair() {

        KeyPair mismatched = new KeyPair(
                primaryKeyPair.getPublic(),
                secondaryKeyPair.getPrivate()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProvider(mismatched)
        );
    }

    @Test
    void shouldRejectWeakKeyPair() throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("RSA");

        generator.initialize(1024);

        KeyPair weakKeyPair =
                generator.generateKeyPair();

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProvider(weakKeyPair)
        );
    }

    @Test
    void shouldRejectNonRsaKeyPair() throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("EC");

        generator.initialize(256);

        KeyPair ecKeyPair =
                generator.generateKeyPair();

        assertThrows(
                IllegalArgumentException.class,
                () -> new RsaKeyProvider(ecKeyPair)
        );
    }

    @Test
    void shouldLoadProviderFromPemFiles()
            throws IOException {

        Path privatePath =
                tempDirectory.resolve("private.pem");

        Path publicPath =
                tempDirectory.resolve("public.pem");

        writePem(
                privatePath,
                "PRIVATE KEY",
                primaryKeyPair.getPrivate().getEncoded()
        );

        writePem(
                publicPath,
                "PUBLIC KEY",
                primaryKeyPair.getPublic().getEncoded()
        );

        var provider = RsaKeyProvider.fromPemFiles(
                privatePath,
                publicPath
        );

        assertArrayEquals(
                primaryKeyPair.getPublic().getEncoded(),
                provider.getPublicKey().getEncoded()
        );

        assertArrayEquals(
                primaryKeyPair.getPrivate().getEncoded(),
                provider.getPrivateKey().getEncoded()
        );

        assertEquals(
                RsaKeyManager.keyId(
                        (RSAPublicKey) primaryKeyPair.getPublic()
                ),
                provider.getKeyId()
        );
    }

    @Test
    void shouldRejectMissingPemFiles() {

        assertThrows(
                IllegalStateException.class,
                () -> RsaKeyProvider.fromPemFiles(
                        tempDirectory.resolve("private.pem"),
                        tempDirectory.resolve("public.pem")
                )
        );
    }

    @Test
    void shouldSignAndVerifyUsingProvidedKeys()
            throws Exception {

        var provider =
                new RsaKeyProvider(primaryKeyPair);

        byte[] message = "WJ LOGISTICS"
                .getBytes(StandardCharsets.UTF_8);

        Signature signer =
                Signature.getInstance("SHA256withRSA");

        signer.initSign(provider.getPrivateKey());
        signer.update(message);

        byte[] signature = signer.sign();

        Signature verifier =
                Signature.getInstance("SHA256withRSA");

        verifier.initVerify(provider.getPublicKey());
        verifier.update(message);

        assertTrue(verifier.verify(signature));
    }

    @Test
    void shouldRedactPrivateKeyInToString() {

        var provider =
                new RsaKeyProvider(primaryKeyPair);

        assertEquals(
                "RsaKeyProvider[keyId="
                        + provider.getKeyId()
                        + ", privateKey=REDACTED]",
                provider.toString()
        );
    }

    private static void writePem(
            Path path,
            String type,
            byte[] encoded
    ) throws IOException {

        String base64 = Base64.getMimeEncoder(
                64,
                new byte[]{'\n'}
        ).encodeToString(encoded);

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

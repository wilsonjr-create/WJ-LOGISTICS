package com.wjlogistics.backend.shared.security.jwt;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;

import java.security.interfaces.RSAPublicKey;
import java.security.interfaces.RSAPrivateKey;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class RsaKeyManagerTest {

    private static KeyPair primaryKeyPair;

    private static KeyPair secondaryKeyPair;

    @BeforeAll
    static void setUp() {

        primaryKeyPair = RsaKeyManager.generate();

        secondaryKeyPair = RsaKeyManager.generate();
    }

    @Test
    void shouldGenerateRsaKeyPair() {

        assertNotNull(primaryKeyPair);

        assertInstanceOf(
                RSAPublicKey.class,
                primaryKeyPair.getPublic()
        );

        assertInstanceOf(
                RSAPrivateKey.class,
                primaryKeyPair.getPrivate()
        );
    }

    @Test
    void shouldGenerate3072BitKeys() {

        var publicKey =
                (RSAPublicKey) primaryKeyPair.getPublic();

        var privateKey =
                (RSAPrivateKey) primaryKeyPair.getPrivate();

        assertEquals(
                3072,
                publicKey.getModulus().bitLength()
        );

        assertEquals(
                3072,
                privateKey.getModulus().bitLength()
        );
    }

    @Test
    void shouldGenerateDifferentKeyPairs() {

        var first =
                (RSAPublicKey) primaryKeyPair.getPublic();

        var second =
                (RSAPublicKey) secondaryKeyPair.getPublic();

        assertNotEquals(
                first.getModulus(),
                second.getModulus()
        );
    }

    @Test
    void shouldValidateMatchingKeyPair() {

        assertDoesNotThrow(
                () -> RsaKeyManager.validate(primaryKeyPair)
        );
    }

    @Test
    void shouldSignAndVerifyMessage() throws Exception {

        byte[] message = "WJ LOGISTICS"
                .getBytes(StandardCharsets.UTF_8);

        Signature signer =
                Signature.getInstance("SHA256withRSA");

        signer.initSign(primaryKeyPair.getPrivate());
        signer.update(message);

        byte[] signature = signer.sign();

        Signature verifier =
                Signature.getInstance("SHA256withRSA");

        verifier.initVerify(primaryKeyPair.getPublic());
        verifier.update(message);

        assertTrue(verifier.verify(signature));
    }

    @Test
    void shouldRejectTamperedMessage() throws Exception {

        Signature signer =
                Signature.getInstance("SHA256withRSA");

        signer.initSign(primaryKeyPair.getPrivate());

        signer.update(
                "original".getBytes(StandardCharsets.UTF_8)
        );

        byte[] signature = signer.sign();

        Signature verifier =
                Signature.getInstance("SHA256withRSA");

        verifier.initVerify(primaryKeyPair.getPublic());

        verifier.update(
                "tampered".getBytes(StandardCharsets.UTF_8)
        );

        assertFalse(verifier.verify(signature));
    }

    @Test
    void shouldRejectSignatureFromDifferentKey()
            throws Exception {

        byte[] message = "WJ LOGISTICS"
                .getBytes(StandardCharsets.UTF_8);

        Signature signer =
                Signature.getInstance("SHA256withRSA");

        signer.initSign(primaryKeyPair.getPrivate());
        signer.update(message);

        byte[] signature = signer.sign();

        Signature verifier =
                Signature.getInstance("SHA256withRSA");

        verifier.initVerify(secondaryKeyPair.getPublic());
        verifier.update(message);

        assertFalse(verifier.verify(signature));
    }

    @Test
    void shouldLoadEncodedKeyPair() {

        KeyPair restored = RsaKeyManager.load(
                primaryKeyPair.getPrivate().getEncoded(),
                primaryKeyPair.getPublic().getEncoded()
        );

        assertArrayEquals(
                primaryKeyPair.getPrivate().getEncoded(),
                restored.getPrivate().getEncoded()
        );

        assertArrayEquals(
                primaryKeyPair.getPublic().getEncoded(),
                restored.getPublic().getEncoded()
        );
    }

    @Test
    void shouldUseExpectedKeyFormats() {

        assertEquals(
                "PKCS#8",
                primaryKeyPair.getPrivate().getFormat()
        );

        assertEquals(
                "X.509",
                primaryKeyPair.getPublic().getFormat()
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
                () -> RsaKeyManager.validate(mismatched)
        );
    }

    @Test
    void shouldRejectMismatchedEncodedKeys() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RsaKeyManager.load(
                        primaryKeyPair.getPrivate().getEncoded(),
                        secondaryKeyPair.getPublic().getEncoded()
                )
        );
    }

    @Test
    void shouldRejectWeakRsaKeys() throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("RSA");

        generator.initialize(1024);

        KeyPair weakKeyPair = generator.generateKeyPair();

        assertThrows(
                IllegalArgumentException.class,
                () -> RsaKeyManager.validate(weakKeyPair)
        );
    }

    @Test
    void shouldAccept2048BitRsaKeys() throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("RSA");

        generator.initialize(2048);

        KeyPair keyPair = generator.generateKeyPair();

        assertDoesNotThrow(
                () -> RsaKeyManager.validate(keyPair)
        );
    }

    @Test
    void shouldRejectNonRsaKeys() throws Exception {

        KeyPairGenerator generator =
                KeyPairGenerator.getInstance("EC");

        generator.initialize(256);

        KeyPair ecKeyPair = generator.generateKeyPair();

        assertThrows(
                IllegalArgumentException.class,
                () -> RsaKeyManager.validate(ecKeyPair)
        );
    }

    @Test
    void shouldRejectInvalidPrivateKeyMaterial() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RsaKeyManager.load(
                        new byte[]{1, 2, 3},
                        primaryKeyPair.getPublic().getEncoded()
                )
        );
    }

    @Test
    void shouldRejectInvalidPublicKeyMaterial() {

        assertThrows(
                IllegalArgumentException.class,
                () -> RsaKeyManager.load(
                        primaryKeyPair.getPrivate().getEncoded(),
                        new byte[]{1, 2, 3}
                )
        );
    }

    @Test
    void shouldRejectNullPrivateKeyMaterial() {

        assertThrows(
                NullPointerException.class,
                () -> RsaKeyManager.load(
                        null,
                        primaryKeyPair.getPublic().getEncoded()
                )
        );
    }

    @Test
    void shouldRejectNullPublicKeyMaterial() {

        assertThrows(
                NullPointerException.class,
                () -> RsaKeyManager.load(
                        primaryKeyPair.getPrivate().getEncoded(),
                        null
                )
        );
    }

    @Test
    void shouldRejectNullKeyPair() {

        assertThrows(
                NullPointerException.class,
                () -> RsaKeyManager.validate(null)
        );
    }

    @Test
    void shouldGenerateDeterministicKeyId() {

        var publicKey =
                (RSAPublicKey) primaryKeyPair.getPublic();

        assertEquals(
                RsaKeyManager.keyId(publicKey),
                RsaKeyManager.keyId(publicKey)
        );
    }

    @Test
    void shouldGenerateDifferentKeyIds() {

        var first =
                (RSAPublicKey) primaryKeyPair.getPublic();

        var second =
                (RSAPublicKey) secondaryKeyPair.getPublic();

        assertNotEquals(
                RsaKeyManager.keyId(first),
                RsaKeyManager.keyId(second)
        );
    }

    @Test
    void shouldGenerateBase64UrlSha256KeyId() {

        var publicKey =
                (RSAPublicKey) primaryKeyPair.getPublic();

        String keyId = RsaKeyManager.keyId(publicKey);

        assertEquals(43, keyId.length());

        assertTrue(keyId.matches("[A-Za-z0-9_-]+"));

        assertEquals(
                32,
                Base64.getUrlDecoder().decode(keyId).length
        );
    }

    @Test
    void shouldPreserveKeyIdAfterRestoration() {

        KeyPair restored = RsaKeyManager.load(
                primaryKeyPair.getPrivate().getEncoded(),
                primaryKeyPair.getPublic().getEncoded()
        );

        assertEquals(
                RsaKeyManager.keyId(
                        (RSAPublicKey) primaryKeyPair.getPublic()),
                RsaKeyManager.keyId(
                        (RSAPublicKey) restored.getPublic())
        );
    }

    @Test
    void shouldRejectNullPublicKeyForKeyId() {

        assertThrows(
                NullPointerException.class,
                () -> RsaKeyManager.keyId(null)
        );
    }
}

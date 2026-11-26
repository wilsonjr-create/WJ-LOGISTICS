package com.wjlogistics.backend.shared.security.jwt;

import java.nio.file.Path;

import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import java.util.Objects;

public final class RsaKeyProvider {

    private final RSAPublicKey publicKey;

    private final RSAPrivateKey privateKey;

    private final String keyId;

    public RsaKeyProvider(KeyPair keyPair) {

        Objects.requireNonNull(
                keyPair,
                "RSA key pair is required"
        );

        RsaKeyManager.validate(keyPair);

        this.publicKey =
                (RSAPublicKey) keyPair.getPublic();

        this.privateKey =
                (RSAPrivateKey) keyPair.getPrivate();

        this.keyId =
                RsaKeyManager.keyId(publicKey);
    }

    public static RsaKeyProvider fromPemFiles(
            Path privateKeyPath,
            Path publicKeyPath
    ) {

        KeyPair keyPair = PemKeyLoader.load(
                privateKeyPath,
                publicKeyPath
        );

        return new RsaKeyProvider(keyPair);
    }

    public RSAPublicKey getPublicKey() {

        return publicKey;
    }

    public RSAPrivateKey getPrivateKey() {

        return privateKey;
    }

    public String getKeyId() {

        return keyId;
    }

    @Override
    public String toString() {

        return "RsaKeyProvider[keyId=" + keyId
                + ", privateKey=REDACTED]";
    }
}

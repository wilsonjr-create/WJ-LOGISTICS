package com.wjlogistics.backend.shared.security.jwt;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

import java.util.Base64;
import java.util.Objects;

public final class RsaKeyManager {

    public static final int DEFAULT_KEY_SIZE = 3072;

    public static final int MIN_KEY_SIZE = 2048;

    private RsaKeyManager() {
    }

    public static KeyPair generate() {

        try {

            KeyPairGenerator generator =
                    KeyPairGenerator.getInstance("RSA");

            generator.initialize(
                    DEFAULT_KEY_SIZE,
                    new SecureRandom()
            );

            KeyPair keyPair = generator.generateKeyPair();

            validate(keyPair);

            return keyPair;

        } catch (GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Unable to generate RSA key pair",
                    exception
            );
        }
    }

    public static KeyPair load(
            byte[] privateKeyBytes,
            byte[] publicKeyBytes
    ) {

        Objects.requireNonNull(
                privateKeyBytes,
                "Private key is required"
        );

        Objects.requireNonNull(
                publicKeyBytes,
                "Public key is required"
        );

        try {

            KeyFactory factory =
                    KeyFactory.getInstance("RSA");

            var privateKey = factory.generatePrivate(
                    new PKCS8EncodedKeySpec(privateKeyBytes)
            );

            var publicKey = factory.generatePublic(
                    new X509EncodedKeySpec(publicKeyBytes)
            );

            KeyPair keyPair =
                    new KeyPair(publicKey, privateKey);

            validate(keyPair);

            return keyPair;

        } catch (GeneralSecurityException exception) {

            throw new IllegalArgumentException(
                    "Invalid RSA key material",
                    exception
            );
        }
    }

    public static void validate(KeyPair keyPair) {

        Objects.requireNonNull(
                keyPair,
                "Key pair is required"
        );

        if (!(keyPair.getPublic() instanceof RSAPublicKey publicKey)
                || !(keyPair.getPrivate() instanceof RSAPrivateKey privateKey)) {

            throw new IllegalArgumentException(
                    "RSA keys are required"
            );
        }

        if (publicKey.getModulus().bitLength() < MIN_KEY_SIZE
                || privateKey.getModulus().bitLength() < MIN_KEY_SIZE) {

            throw new IllegalArgumentException(
                    "RSA keys must contain at least 2048 bits"
            );
        }

        if (!publicKey.getModulus().equals(
                privateKey.getModulus())) {

            throw new IllegalArgumentException(
                    "RSA keys do not belong to the same pair"
            );
        }

        try {

            byte[] challenge = new byte[32];

            new SecureRandom().nextBytes(challenge);

            Signature signer =
                    Signature.getInstance("SHA256withRSA");

            signer.initSign(privateKey);
            signer.update(challenge);

            byte[] signature = signer.sign();

            Signature verifier =
                    Signature.getInstance("SHA256withRSA");

            verifier.initVerify(publicKey);
            verifier.update(challenge);

            if (!verifier.verify(signature)) {

                throw new IllegalArgumentException(
                        "RSA key pair verification failed"
                );
            }

        } catch (GeneralSecurityException exception) {

            throw new IllegalArgumentException(
                    "Unable to verify RSA key pair",
                    exception
            );
        }
    }

    public static String keyId(RSAPublicKey publicKey) {

        Objects.requireNonNull(
                publicKey,
                "Public key is required"
        );

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] fingerprint =
                    digest.digest(publicKey.getEncoded());

            return Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(fingerprint);

        } catch (GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Unable to calculate RSA key identifier",
                    exception
            );
        }
    }
}

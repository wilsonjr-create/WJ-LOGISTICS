package com.wjlogistics.backend.shared.security.jwt;

import java.io.IOException;
import java.io.InputStream;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.security.KeyPair;

import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

public final class PemKeyLoader {

    private static final int MAX_PEM_SIZE = 16384;

    private static final String PRIVATE_KEY_TYPE =
            "PRIVATE KEY";

    private static final String PUBLIC_KEY_TYPE =
            "PUBLIC KEY";

    private PemKeyLoader() {
    }

    public static KeyPair load(
            Path privateKeyPath,
            Path publicKeyPath
    ) {

        Objects.requireNonNull(
                privateKeyPath,
                "Private key path is required"
        );

        Objects.requireNonNull(
                publicKeyPath,
                "Public key path is required"
        );

        byte[] privateKeyBytes = null;

        byte[] publicKeyBytes = null;

        try {

            privateKeyBytes = readPem(
                    privateKeyPath,
                    PRIVATE_KEY_TYPE
            );

            publicKeyBytes = readPem(
                    publicKeyPath,
                    PUBLIC_KEY_TYPE
            );

            return RsaKeyManager.load(
                    privateKeyBytes,
                    publicKeyBytes
            );

        } catch (IOException exception) {

            throw new IllegalStateException(
                    "Unable to read RSA key files",
                    exception
            );

        } finally {

            if (privateKeyBytes != null) {

                Arrays.fill(privateKeyBytes, (byte) 0);
            }

            if (publicKeyBytes != null) {

                Arrays.fill(publicKeyBytes, (byte) 0);
            }
        }
    }

    private static byte[] readPem(
            Path path,
            String keyType
    ) throws IOException {

        byte[] content;

        try (InputStream input = Files.newInputStream(path)) {

            content = input.readNBytes(MAX_PEM_SIZE + 1);
        }

        try {

            if (content.length == 0
                    || content.length > MAX_PEM_SIZE) {

                throw new IllegalArgumentException(
                        "Invalid PEM file size"
                );
            }

            String pem = new String(
                    content,
                    StandardCharsets.US_ASCII
            ).strip();

            return decodePem(pem, keyType);

        } finally {

            Arrays.fill(content, (byte) 0);
        }
    }

    private static byte[] decodePem(
            String pem,
            String keyType
    ) {

        String header =
                "-----BEGIN " + keyType + "-----";

        String footer =
                "-----END " + keyType + "-----";

        if (!pem.startsWith(header)
                || !pem.endsWith(footer)) {

            throw new IllegalArgumentException(
                    "Unexpected PEM key format"
            );
        }

        String encoded = pem.substring(
                header.length(),
                pem.length() - footer.length()
        ).replaceAll("\\s+", "");

        if (encoded.isEmpty()
                || !encoded.matches("[A-Za-z0-9+/]+={0,2}")) {

            throw new IllegalArgumentException(
                    "Invalid PEM key content"
            );
        }

        try {

            return Base64.getDecoder().decode(encoded);

        } catch (IllegalArgumentException exception) {

            throw new IllegalArgumentException(
                    "Invalid PEM Base64 encoding"
            );
        }
    }
}

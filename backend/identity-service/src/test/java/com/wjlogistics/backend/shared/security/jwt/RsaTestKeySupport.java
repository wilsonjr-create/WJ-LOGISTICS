package com.wjlogistics.backend.shared.security.jwt;

import org.springframework.test.context.DynamicPropertyRegistry;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import java.security.KeyPair;

import java.util.Arrays;
import java.util.Base64;

public final class RsaTestKeySupport {

    private static final KeyPair KEY_PAIR =
            RsaKeyManager.generate();

    private static final Path KEY_DIRECTORY =
            createKeyDirectory();

    private static final Path PRIVATE_KEY =
            KEY_DIRECTORY.resolve("private.pem");

    private static final Path PUBLIC_KEY =
            KEY_DIRECTORY.resolve("public.pem");

    static {

        try {

            writePem(
                    PRIVATE_KEY,
                    "PRIVATE KEY",
                    KEY_PAIR.getPrivate().getEncoded()
            );

            writePem(
                    PUBLIC_KEY,
                    "PUBLIC KEY",
                    KEY_PAIR.getPublic().getEncoded()
            );

        } catch (IOException exception) {

            throw new IllegalStateException(
                    "Unable to initialize RSA test keys",
                    exception
            );
        }
    }

    private RsaTestKeySupport() {
    }

    public static void registerProperties(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "wjlogistics.security.jwt.keys.private-key-path",
                () -> PRIVATE_KEY.toString()
        );

        registry.add(
                "wjlogistics.security.jwt.keys.public-key-path",
                () -> PUBLIC_KEY.toString()
        );
    }

    public static Path privateKeyPath() {

        return PRIVATE_KEY;
    }

    public static Path publicKeyPath() {

        return PUBLIC_KEY;
    }

    public static KeyPair keyPair() {

        return KEY_PAIR;
    }

    private static Path createKeyDirectory() {

        try {

            Path directory = Files.createTempDirectory(
                    "wjlogistics-rsa-test-"
            );

            directory.toFile().deleteOnExit();

            return directory;

        } catch (IOException exception) {

            throw new IllegalStateException(
                    "Unable to create RSA test directory",
                    exception
            );
        }
    }

    private static void writePem(
            Path path,
            String type,
            byte[] encoded
    ) throws IOException {

        try {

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
                    StandardCharsets.US_ASCII,
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE
            );

            path.toFile().deleteOnExit();

        } finally {

            Arrays.fill(encoded, (byte) 0);
        }
    }
}

package com.wjlogistics.backend.shared.security.jwt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Objects;

public final class RsaPublicKeyProvider {

    private static final int MAX_PEM_SIZE = 16384;

    private final RSAPublicKey publicKey;

    private final String keyId;

    public RsaPublicKeyProvider(RSAPublicKey publicKey) {

        this.publicKey = Objects.requireNonNull(
                publicKey, "RSA public key is required");

        if (publicKey.getModulus().bitLength() < 2048) {
            throw new IllegalArgumentException(
                    "RSA public key must contain at least 2048 bits");
        }

        try {

            byte[] fingerprint = MessageDigest
                    .getInstance("SHA-256")
                    .digest(publicKey.getEncoded());

            this.keyId = Base64.getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(fingerprint);

        } catch (GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Unable to calculate RSA key identifier",
                    exception);
        }
    }

    public static RsaPublicKeyProvider fromPemFile(Path path) {

        Objects.requireNonNull(path, "Public key path is required");

        if (!path.isAbsolute()) {
            throw new IllegalArgumentException(
                    "Public key path must be absolute");
        }

        try (InputStream input = Files.newInputStream(path)) {

            byte[] content = input.readNBytes(MAX_PEM_SIZE + 1);

            if (content.length == 0
                    || content.length > MAX_PEM_SIZE) {

                throw new IllegalArgumentException(
                        "Invalid public PEM size");
            }

            String pem = new String(
                    content, StandardCharsets.US_ASCII).strip();

            String header = "-----BEGIN PUBLIC KEY-----";
            String footer = "-----END PUBLIC KEY-----";

            if (!pem.startsWith(header)
                    || !pem.endsWith(footer)) {

                throw new IllegalArgumentException(
                        "Unexpected public PEM format");
            }

            String encoded = pem.substring(
                    header.length(),
                    pem.length() - footer.length()
            ).replaceAll("\\s+", "");

            if (encoded.isEmpty()
                    || !encoded.matches("[A-Za-z0-9+/]+={0,2}")) {

                throw new IllegalArgumentException(
                        "Invalid public PEM content");
            }

            byte[] der = Base64.getDecoder().decode(encoded);

            var key = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(der));

            if (!(key instanceof RSAPublicKey rsaKey)) {
                throw new IllegalArgumentException(
                        "RSA public key is required");
            }

            return new RsaPublicKeyProvider(rsaKey);

        } catch (IOException | GeneralSecurityException exception) {

            throw new IllegalStateException(
                    "Unable to load RSA public key",
                    exception);
        }
    }

    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    public String getKeyId() {
        return keyId;
    }
}

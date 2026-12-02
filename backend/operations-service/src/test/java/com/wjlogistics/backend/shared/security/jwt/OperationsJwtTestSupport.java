package com.wjlogistics.backend.shared.security.jwt;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

public abstract class OperationsJwtTestSupport {

    private static final KeyPair KEY_PAIR = generateKeyPair();

    private static final Path PUBLIC_PEM = createPublicPem();

    public static KeyPair generateKeyPair() {

        try {

            KeyPairGenerator generator =
                    KeyPairGenerator.getInstance("RSA");

            generator.initialize(2048);

            return generator.generateKeyPair();

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Unable to generate ephemeral test key", exception);
        }
    }

    public static KeyPair keyPair() {
        return KEY_PAIR;
    }

    private static Path createPublicPem() {

        try {

            Path file = Files.createTempFile(
                    "wj-operations-public-", ".pem");

            file.toFile().deleteOnExit();

            String encoded = Base64.getMimeEncoder(
                    64, new byte[]{'\n'})
                    .encodeToString(
                            KEY_PAIR.getPublic().getEncoded());

            Files.writeString(
                    file,
                    "-----BEGIN PUBLIC KEY-----\n"
                            + encoded
                            + "\n-----END PUBLIC KEY-----\n",
                    StandardCharsets.US_ASCII);

            return file;

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Unable to create test public key", exception);
        }
    }

    @DynamicPropertySource
    static void registerJwtProperties(
            DynamicPropertyRegistry registry
    ) {

        registry.add(
                "wjlogistics.security.jwt.public-key-path",
                () -> PUBLIC_PEM.toString());

        registry.add(
                "wjlogistics.security.jwt.issuer",
                () -> "wjlogistics");

        registry.add(
                "wjlogistics.security.jwt.audience",
                () -> "wjlogistics-api");

        registry.add(
                "wjlogistics.security.jwt.access-token-ttl",
                () -> "15m");

        registry.add(
                "wjlogistics.security.jwt.clock-skew",
                () -> "30s");
    }

    public static String token(String role) throws Exception {

        Instant now = Instant.now();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("wjlogistics")
                .audience("wjlogistics-api")
                .subject(UUID.randomUUID().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(900)))
                .claim("role", role)
                .claim("token_use", "access")
                .build();

        var provider = new RsaPublicKeyProvider(
                (RSAPublicKey) KEY_PAIR.getPublic());

        SignedJWT token = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .keyID(provider.getKeyId())
                        .build(),
                claims);

        token.sign(new RSASSASigner(KEY_PAIR.getPrivate()));

        return token.serialize();
    }
}

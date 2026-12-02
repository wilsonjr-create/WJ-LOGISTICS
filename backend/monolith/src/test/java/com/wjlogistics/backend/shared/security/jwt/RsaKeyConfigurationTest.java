package com.wjlogistics.backend.shared.security.jwt;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class RsaKeyConfigurationTest {

    private static final String PREFIX =
            "wjlogistics.security.jwt.keys.";

    @TempDir
    Path tempDirectory;

    private final ApplicationContextRunner contextRunner =
            new ApplicationContextRunner()
                    .withUserConfiguration(RsaKeyConfiguration.class);

    private ApplicationContextRunner configuredContext(
            Path privateKey,
            Path publicKey
    ) {

        return contextRunner.withPropertyValues(
                PREFIX + "private-key-path=" + privateKey,
                PREFIX + "public-key-path=" + publicKey
        );
    }

    private ApplicationContextRunner validContext() {

        return configuredContext(
                RsaTestKeySupport.privateKeyPath(),
                RsaTestKeySupport.publicKeyPath()
        );
    }

    @Test
    void shouldRegisterRsaKeyProvider() {

        validContext().run(context -> {

            assertNull(context.getStartupFailure());

            assertEquals(
                    1,
                    context.getBeansOfType(RsaKeyProvider.class).size()
            );
        });
    }

    @Test
    void shouldRegisterRsaKeyProperties() {

        validContext().run(context -> {

            assertNull(context.getStartupFailure());

            assertEquals(
                    1,
                    context.getBeansOfType(RsaKeyProperties.class).size()
            );
        });
    }

    @Test
    void shouldLoadExpectedPublicKey() {

        validContext().run(context -> {

            assertNull(context.getStartupFailure());

            var provider = context.getBean(RsaKeyProvider.class);

            assertArrayEquals(
                    RsaTestKeySupport.keyPair().getPublic().getEncoded(),
                    provider.getPublicKey().getEncoded()
            );
        });
    }

    @Test
    void shouldLoadExpectedPrivateKey() {

        validContext().run(context -> {

            assertNull(context.getStartupFailure());

            var provider = context.getBean(RsaKeyProvider.class);

            assertTrue(
                    RsaTestKeySupport.keyPair().getPrivate()
                            .equals(provider.getPrivateKey()),
                    "RSA private key mismatch"
            );
        });
    }

    @Test
    void shouldUseExpectedKeyId() {

        validContext().run(context -> {

            assertNull(context.getStartupFailure());

            var provider = context.getBean(RsaKeyProvider.class);

            assertEquals(
                    RsaKeyManager.keyId(provider.getPublicKey()),
                    provider.getKeyId()
            );
        });
    }

    @Test
    void shouldRegisterProviderAsSingleton() {

        validContext().run(context -> {

            assertNull(context.getStartupFailure());

            assertSame(
                    context.getBean(RsaKeyProvider.class),
                    context.getBean(RsaKeyProvider.class)
            );
        });
    }

    @Test
    void shouldRejectMissingProperties() {

        contextRunner.run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectMissingPrivateKeyProperty() {

        contextRunner.withPropertyValues(
                PREFIX + "public-key-path="
                        + RsaTestKeySupport.publicKeyPath()
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectMissingPublicKeyProperty() {

        contextRunner.withPropertyValues(
                PREFIX + "private-key-path="
                        + RsaTestKeySupport.privateKeyPath()
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectMissingPrivateKeyFile() {

        configuredContext(
                tempDirectory.resolve("missing-private.pem"),
                RsaTestKeySupport.publicKeyPath()
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectMissingPublicKeyFile() {

        configuredContext(
                RsaTestKeySupport.privateKeyPath(),
                tempDirectory.resolve("missing-public.pem")
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectInvalidPrivateKeyFile() throws Exception {

        Path invalidKey = tempDirectory.resolve("invalid-private.pem");

        Files.writeString(invalidKey, "INVALID RSA PRIVATE KEY");

        configuredContext(
                invalidKey,
                RsaTestKeySupport.publicKeyPath()
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectInvalidPublicKeyFile() throws Exception {

        Path invalidKey = tempDirectory.resolve("invalid-public.pem");

        Files.writeString(invalidKey, "INVALID RSA PUBLIC KEY");

        configuredContext(
                RsaTestKeySupport.privateKeyPath(),
                invalidKey
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectSwappedKeyFiles() {

        configuredContext(
                RsaTestKeySupport.publicKeyPath(),
                RsaTestKeySupport.privateKeyPath()
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectIdenticalKeyPaths() {

        configuredContext(
                RsaTestKeySupport.privateKeyPath(),
                RsaTestKeySupport.privateKeyPath()
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }

    @Test
    void shouldRejectRelativeKeyPaths() {

        configuredContext(
                Path.of("keys/private.pem"),
                Path.of("keys/public.pem")
        ).run(context ->
                assertNotNull(context.getStartupFailure())
        );
    }
}

package com.wjlogistics.backend.shared.security.jwt;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.file.Path;

@ConfigurationProperties(
        prefix = "wjlogistics.security.jwt.keys"
)
@Validated
public record RsaKeyProperties(

        @NotBlank
        String privateKeyPath,

        @NotBlank
        String publicKeyPath

) {

    public RsaKeyProperties {

        Path privatePath = validatePath(
                privateKeyPath,
                "Private key path"
        );

        Path publicPath = validatePath(
                publicKeyPath,
                "Public key path"
        );

        if (privatePath.equals(publicPath)) {

            throw new IllegalArgumentException(
                    "Private and public key paths must be different"
            );
        }
    }

    public Path privateKeyFile() {

        return Path.of(privateKeyPath).normalize();
    }

    public Path publicKeyFile() {

        return Path.of(publicKeyPath).normalize();
    }

    private static Path validatePath(
            String value,
            String field
    ) {

        if (value == null || value.isBlank()) {

            throw new IllegalArgumentException(
                    field + " is required"
            );
        }

        Path path = Path.of(value).normalize();

        if (!path.isAbsolute()) {

            throw new IllegalArgumentException(
                    field + " must be absolute"
            );
        }

        return path;
    }

    @Override
    public String toString() {

        return "RsaKeyProperties[paths=REDACTED]";
    }
}

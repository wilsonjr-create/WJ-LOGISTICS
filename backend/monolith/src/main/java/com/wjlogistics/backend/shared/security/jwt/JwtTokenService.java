package com.wjlogistics.backend.shared.security.jwt;

import com.wjlogistics.backend.identity.domain.User;

import org.springframework.stereotype.Service;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class JwtTokenService {

    private static final String ACCESS_TOKEN_USE = "access";

    private final JwtEncoder jwtEncoder;

    private final JwtProperties properties;

    private final RsaKeyProvider keyProvider;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            JwtProperties properties,
            RsaKeyProvider keyProvider
    ) {

        this.jwtEncoder = Objects.requireNonNull(
                jwtEncoder,
                "JWT encoder is required"
        );

        this.properties = Objects.requireNonNull(
                properties,
                "JWT properties are required"
        );

        this.keyProvider = Objects.requireNonNull(
                keyProvider,
                "RSA key provider is required"
        );
    }

    public Jwt generateAccessToken(User user) {

        Objects.requireNonNull(
                user,
                "User is required"
        );

        if (!user.canAuthenticate()) {

            throw new IllegalStateException(
                    "User is not eligible for authentication"
            );
        }

        Instant issuedAt = Instant.now()
                .truncatedTo(ChronoUnit.SECONDS);

        Instant expiresAt = issuedAt.plusSeconds(
                properties.accessTokenTtl().toSeconds()
        );

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .audience(List.of(properties.audience()))
                .issuedAt(issuedAt)
                .notBefore(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("role", user.getRole().name())
                .claim("token_use", ACCESS_TOKEN_USE)
                .build();

        JwsHeader header = JwsHeader
                .with(SignatureAlgorithm.RS256)
                .keyId(keyProvider.getKeyId())
                .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(
                        header,
                        claims
                )
        );
    }

    public long getAccessTokenExpiresIn() {

        return properties.accessTokenTtl().toSeconds();
    }
}

package com.wjlogistics.backend.shared.security.jwt;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;

import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

@Configuration(proxyBeanMethods = false)
public class JwtDecoderConfiguration {

    @Bean
    public JwtDecoder jwtDecoder(
            RsaPublicKeyProvider keyProvider,
            JwtProperties properties
    ) {

        NimbusJwtDecoder decoder =
                NimbusJwtDecoder
                        .withPublicKey(
                                keyProvider.getPublicKey()
                        )
                        .signatureAlgorithm(
                                SignatureAlgorithm.RS256
                        )
                        .build();

        var defaultClaimConverter =
                org.springframework.security.oauth2.jwt
                        .MappedJwtClaimSetConverter
                        .withDefaults(java.util.Map.of());

        decoder.setClaimSetConverter(originalClaims -> {

            boolean hasOriginalIssuedAt =
                    originalClaims.get("iat") != null;

            var convertedClaims =
                    new java.util.HashMap<>(
                            defaultClaimConverter.convert(
                                    originalClaims
                            )
                    );

            if (!hasOriginalIssuedAt) {

                convertedClaims.remove("iat");
            }

            return convertedClaims;
        });

        OAuth2TokenValidator<Jwt> issuerValidator =
                new JwtIssuerValidator(
                        properties.issuer()
                );

        OAuth2TokenValidator<Jwt> timestampValidator =
                new JwtTimestampValidator(
                        properties.clockSkew()
                );

        OAuth2TokenValidator<Jwt> audienceValidator =
                token -> {

                    if (token.getAudience() != null
                            && token.getAudience().contains(
                                    properties.audience()
                            )) {

                        return OAuth2TokenValidatorResult
                                .success();
                    }

                    return OAuth2TokenValidatorResult.failure(
                            new OAuth2Error(
                                    "invalid_token",
                                    "Invalid token audience",
                                    null
                            )
                    );
                };

        OAuth2TokenValidator<Jwt> expirationValidator =
                token -> {

                    if (token.getExpiresAt() != null) {

                        return OAuth2TokenValidatorResult
                                .success();
                    }

                    return OAuth2TokenValidatorResult.failure(
                            new OAuth2Error(
                                    "invalid_token",
                                    "Token expiration is required",
                                    null
                            )
                    );
                };

        OAuth2TokenValidator<Jwt> accessTokenValidator =
                new AccessTokenValidator(
                        properties,
                        keyProvider.getKeyId()
                );

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        issuerValidator,
                        timestampValidator,
                        audienceValidator,
                        expirationValidator,
                        accessTokenValidator
                )
        );

        return decoder;
    }
}

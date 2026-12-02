package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.shared.security.jwt.JwtProperties;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Service
public class RefreshTokenIssuanceService {

    private final RefreshTokenGenerator generator;

    private final RefreshTokenFamilyRepository familyRepository;

    private final RefreshTokenRepository tokenRepository;

    private final JwtProperties jwtProperties;

    public RefreshTokenIssuanceService(
            RefreshTokenGenerator generator,
            RefreshTokenFamilyRepository familyRepository,
            RefreshTokenRepository tokenRepository,
            JwtProperties jwtProperties
    ) {

        this.generator = Objects.requireNonNull(
                generator,
                "Refresh token generator is required"
        );

        this.familyRepository = Objects.requireNonNull(
                familyRepository,
                "Refresh token family repository is required"
        );

        this.tokenRepository = Objects.requireNonNull(
                tokenRepository,
                "Refresh token repository is required"
        );

        this.jwtProperties = Objects.requireNonNull(
                jwtProperties,
                "JWT properties are required"
        );
    }

    /**
     * Issues a refresh token for an already authenticated user.
     *
     * The caller must hold the user write lock and an active
     * transaction before invoking this method.
     *
     * Lock acquisition order:
     * user, refresh token family, refresh token.
     *
     * Only the token hash is persisted.
     * The raw token is returned exclusively for client delivery.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public IssuedRefreshToken issue(User user) {

        Objects.requireNonNull(
                user,
                "Authenticated user is required"
        );

        if (!user.canAuthenticate()) {

            throw new IllegalStateException(
                    "User is not eligible for refresh token issuance"
            );
        }

        Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

        Instant expiresAt = createdAt.plus(
                jwtProperties.refreshTokenTtl()
        );

        GeneratedRefreshToken generated =
                generator.generate();

        RefreshTokenFamily family = new RefreshTokenFamily(
                user.getId(),
                createdAt,
                expiresAt
        );

        RefreshTokenFamily persistedFamily =
                Objects.requireNonNull(
                        familyRepository.save(family),
                        "Persisted refresh token family is required"
                );

        RefreshToken token = new RefreshToken(
                persistedFamily.getId(),
                generated.tokenHash(),
                createdAt,
                expiresAt
        );

        RefreshToken persistedToken = Objects.requireNonNull(
                tokenRepository.save(token),
                "Persisted refresh token is required"
        );

        Instant effectiveExpiration =
                persistedToken.getExpiresAt().isBefore(
                        persistedFamily.getExpiresAt()
                )
                ? persistedToken.getExpiresAt()
                : persistedFamily.getExpiresAt();

        return new IssuedRefreshToken(
                generated.rawToken(),
                effectiveExpiration
        );
    }
}

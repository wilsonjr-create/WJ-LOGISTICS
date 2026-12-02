package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.application.dto.AuthenticationResponse;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;
import com.wjlogistics.backend.shared.security.jwt.JwtTokenService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

@Service
public class RefreshTokenRotationTransactionService {

    private final UserRepository users;

    private final RefreshTokenFamilyRepository families;

    private final RefreshTokenRepository tokens;

    private final RefreshTokenGenerator generator;

    private final JwtTokenService jwtTokenService;

    public RefreshTokenRotationTransactionService(
            UserRepository users,
            RefreshTokenFamilyRepository families,
            RefreshTokenRepository tokens,
            RefreshTokenGenerator generator,
            JwtTokenService jwtTokenService
    ) {
        this.users = Objects.requireNonNull(users);
        this.families = Objects.requireNonNull(families);
        this.tokens = Objects.requireNonNull(tokens);
        this.generator = Objects.requireNonNull(generator);
        this.jwtTokenService = Objects.requireNonNull(jwtTokenService);
    }

    /**
     * Initial reads locate the aggregate.
     * All security decisions use the subsequently locked state.
     *
     * Lock order: user, family, token.
     *
     * Empty results represent committed credential rejection.
     * Infrastructure failures propagate and trigger rollback.
     */
    @Transactional(timeout = 15)
    public Optional<AuthenticationResult> rotate(String tokenHash) {

        var candidate = tokens.findByTokenHash(tokenHash);

        if (candidate.isEmpty()) {
            return Optional.empty();
        }

        var candidateToken = candidate.get();

        var candidateFamily = families.findById(
                candidateToken.getFamilyId()
        );

        if (candidateFamily.isEmpty()) {
            return Optional.empty();
        }

        var userId = candidateFamily.get().getUserId();

        var lockedUser = users.findByIdForUpdate(userId);

        if (lockedUser.isEmpty()) {
            return Optional.empty();
        }

        var lockedFamily = families.findByIdForUpdate(
                candidateToken.getFamilyId()
        );

        if (lockedFamily.isEmpty()) {
            return Optional.empty();
        }

        var user = lockedUser.get();
        var family = lockedFamily.get();

        if (!family.getUserId().equals(user.getId())) {
            return Optional.empty();
        }

        var lockedToken = tokens.findByIdForUpdate(
                candidateToken.getId()
        );

        if (lockedToken.isEmpty()) {
            return Optional.empty();
        }

        var token = lockedToken.get();

        if (!token.getFamilyId().equals(family.getId())
                || !token.getTokenHash().equals(tokenHash)) {
            return Optional.empty();
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);

        if (!family.isActive(now)) {
            return Optional.empty();
        }

        if (token.isConsumed()) {

            family.revoke(
                    RefreshTokenRevocationReason.TOKEN_REUSE,
                    now
            );

            families.save(family);

            // Return normally so the revocation commits.
            return Optional.empty();
        }

        if (!user.canAuthenticate()) {

            family.revoke(
                    RefreshTokenRevocationReason.ACCOUNT_DISABLED,
                    now
            );

            families.save(family);

            return Optional.empty();
        }

        if (!token.isUsable(now)) {
            return Optional.empty();
        }

        // Preserve the original absolute session lifetime.
        Instant expiresAt = token.getExpiresAt().isBefore(
                family.getExpiresAt()
        )
                ? token.getExpiresAt()
                : family.getExpiresAt();

        if (!expiresAt.isAfter(now)) {
            return Optional.empty();
        }

        token.consume(now);

        var consumed = tokens.save(token);

        if (!now.equals(consumed.getConsumedAt())) {
            throw new IllegalStateException(
                    "Refresh token consumption was not persisted"
            );
        }

        // The old token must be flushed before inserting its successor.
        GeneratedRefreshToken generated = generator.generate();

        RefreshToken replacement = new RefreshToken(
                family.getId(),
                generated.tokenHash(),
                now,
                expiresAt
        );

        RefreshToken persisted = tokens.save(replacement);

        Instant effectiveExpiration =
                persisted.getExpiresAt().isBefore(family.getExpiresAt())
                        ? persisted.getExpiresAt()
                        : family.getExpiresAt();

        // Signing failures must roll back consumption and replacement.
        var accessToken = jwtTokenService.generateAccessToken(user);

        AuthenticationResponse response = new AuthenticationResponse(
                accessToken.getTokenValue(),
                "Bearer",
                jwtTokenService.getAccessTokenExpiresIn(),
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getRole()
        );

        return Optional.of(new AuthenticationResult(
                response,
                new IssuedRefreshToken(
                        generated.rawToken(),
                        effectiveExpiration
                )
        ));
    }
}

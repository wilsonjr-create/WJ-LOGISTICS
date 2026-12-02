package com.wjlogistics.backend.identity.application.security;

import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

@Service
public class RefreshTokenLogoutService {

    private final UserRepository users;

    private final RefreshTokenFamilyRepository families;

    private final RefreshTokenRepository tokens;

    private final RefreshTokenGenerator generator;

    public RefreshTokenLogoutService(
            UserRepository users,
            RefreshTokenFamilyRepository families,
            RefreshTokenRepository tokens,
            RefreshTokenGenerator generator
    ) {

        this.users = Objects.requireNonNull(users);
        this.families = Objects.requireNonNull(families);
        this.tokens = Objects.requireNonNull(tokens);
        this.generator = Objects.requireNonNull(generator);
    }

    /**
     * Revokes only the family identified by the presented token.
     *
     * Missing, malformed, unknown and already revoked credentials
     * are treated as successful no-op logout operations.
     *
     * Lock order: user, family, token.
     *
     * Infrastructure failures propagate and trigger rollback.
     */
    @Transactional(timeout = 15)
    public void logout(String rawToken) {

        if (rawToken == null || rawToken.length() != 43) {
            return;
        }

        String tokenHash;

        try {
            tokenHash = generator.hash(rawToken);
        } catch (IllegalArgumentException exception) {
            return;
        }

        var candidate = tokens.findByTokenHash(tokenHash);

        if (candidate.isEmpty()) {
            return;
        }

        var candidateToken = candidate.get();

        var candidateFamily = families.findById(
                candidateToken.getFamilyId()
        );

        if (candidateFamily.isEmpty()) {
            return;
        }

        var userId = candidateFamily.get().getUserId();

        if (users.findByIdForUpdate(userId).isEmpty()) {
            return;
        }

        var lockedFamily = families.findByIdForUpdate(
                candidateToken.getFamilyId()
        );

        if (lockedFamily.isEmpty()) {
            return;
        }

        var family = lockedFamily.get();

        if (!family.getUserId().equals(userId)) {
            return;
        }

        var lockedToken = tokens.findByIdForUpdate(
                candidateToken.getId()
        );

        if (lockedToken.isEmpty()) {
            return;
        }

        var token = lockedToken.get();

        if (!token.getFamilyId().equals(family.getId())
                || !token.getTokenHash().equals(tokenHash)) {
            return;
        }

        Instant now = Instant.now()
                .truncatedTo(ChronoUnit.MICROS);

        if (!family.isActive(now)) {
            return;
        }

        // Logout also accepts consumed tokens belonging to the
        // same active family, preventing rotation/logout races
        // from accidentally leaving that session renewable.
        family.revoke(
                RefreshTokenRevocationReason.LOGOUT,
                now
        );

        var persisted = families.save(family);

        if (!persisted.isRevoked()) {
            throw new IllegalStateException(
                    "Logout revocation was not persisted"
            );
        }
    }
}

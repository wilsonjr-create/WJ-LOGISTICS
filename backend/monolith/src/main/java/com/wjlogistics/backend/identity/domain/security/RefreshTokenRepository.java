package com.wjlogistics.backend.identity.domain.security;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository {

    RefreshToken save(
            RefreshToken token
    );

    Optional<RefreshToken> findById(
            UUID id
    );

    /**
     * Locates a token by its SHA-256 hash.
     * Includes consumed and expired tokens.
     * This lookup does not acquire a write lock.
     */
    Optional<RefreshToken> findByTokenHash(
            String tokenHash
    );

    /**
     * Requires an active transaction.
     * Implementations must acquire a pessimistic write lock.
     *
     * Callers must acquire the user and family locks
     * before acquiring the token lock.
     *
     * Implementations must return the current persisted state.
     */
    Optional<RefreshToken> findByIdForUpdate(
            UUID id
    );

    /**
     * Returns the complete token history of a family,
     * including consumed and expired tokens.
     */
    List<RefreshToken> findByFamilyId(
            UUID familyId
    );

    /**
     * Returns the unconsumed token of a family, if present.
     *
     * An unconsumed token may still be expired or belong
     * to a revoked family.
     *
     * Callers performing mutations must hold the family lock.
     */
    Optional<RefreshToken> findUnconsumedByFamilyId(
            UUID familyId
    );
}

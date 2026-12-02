package com.wjlogistics.backend.identity.domain.security;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenFamilyRepository {

    RefreshTokenFamily save(
            RefreshTokenFamily family
    );

    Optional<RefreshTokenFamily> findById(
            UUID id
    );

    /**
     * Requires an active transaction.
     * Implementations must acquire a pessimistic write lock.
     */
    Optional<RefreshTokenFamily> findByIdForUpdate(
            UUID id
    );

    List<RefreshTokenFamily> findByUserId(
            UUID userId
    );

    /**
     * Requires an active transaction.
     * Returns unrevoked families, including expired families,
     * locked in deterministic ID order.
     *
     * Callers must acquire the user lock before family locks.
     */
    List<RefreshTokenFamily> findUnrevokedByUserIdForUpdate(
            UUID userId
    );
}

package com.wjlogistics.backend.identity.infrastructure.persistence.repository;

import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenJpaEntity;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for refresh tokens.
 *
 * Raw refresh tokens must never be stored or queried.
 *
 * Lock acquisition order:
 * user, refresh token family, refresh token.
 */
public interface RefreshTokenJpaRepository
        extends JpaRepository<RefreshTokenJpaEntity, UUID> {

    /**
     * Finds a token by its SHA-256 hash.
     *
     * Consumed and expired tokens are deliberately included
     * to support reuse detection and security auditing.
     *
     * This query does not acquire a write lock.
     */
    Optional<RefreshTokenJpaEntity> findByTokenHash(
            String tokenHash
    );

    /**
     * Acquires a pessimistic write lock on a token.
     *
     * Requires an active transaction.
     * The corresponding user and family locks must be
     * acquired before invoking this method.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT token
            FROM RefreshTokenJpaEntity token
            WHERE token.id = :id
            """)
    Optional<RefreshTokenJpaEntity> findByIdForUpdate(
            @Param("id") UUID id
    );

    /**
     * Returns the complete token history of a family.
     *
     * Consumed and expired tokens are included.
     */
    List<RefreshTokenJpaEntity> findByFamilyId(
            UUID familyId
    );

    /**
     * Finds the unconsumed token of a family.
     *
     * The database guarantees at most one unconsumed
     * token per family.
     *
     * An unconsumed token is not necessarily usable.
     * Expiration and family revocation must be checked
     * separately by the application service.
     */
    Optional<RefreshTokenJpaEntity>
            findByFamilyIdAndConsumedAtIsNull(
                    UUID familyId
            );
}

package com.wjlogistics.backend.identity.infrastructure.persistence.repository;

import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenFamilyJpaEntity;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence repository for refresh token families.
 *
 * Write locks require an active transaction.
 *
 * Lock acquisition order:
 * user, refresh token family, refresh token.
 */
public interface RefreshTokenFamilyJpaRepository
        extends JpaRepository<RefreshTokenFamilyJpaEntity, UUID> {

    List<RefreshTokenFamilyJpaEntity> findByUserId(UUID userId);

    /**
     * Acquires a pessimistic write lock on a single family.
     *
     * The caller must acquire the corresponding user lock first.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT family
            FROM RefreshTokenFamilyJpaEntity family
            WHERE family.id = :id
            """)
    Optional<RefreshTokenFamilyJpaEntity> findByIdForUpdate(
            @Param("id") UUID id
    );

    /**
     * Locks all unrevoked families belonging to a user.
     *
     * Expired families are deliberately included.
     * Families are ordered by identifier to provide a consistent
     * lock acquisition order.
     *
     * The caller must acquire the corresponding user lock first.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT family
            FROM RefreshTokenFamilyJpaEntity family
            WHERE family.userId = :userId
              AND family.revokedAt IS NULL
            ORDER BY family.id ASC
            """)
    List<RefreshTokenFamilyJpaEntity> findUnrevokedByUserIdForUpdate(
            @Param("userId") UUID userId
    );
}

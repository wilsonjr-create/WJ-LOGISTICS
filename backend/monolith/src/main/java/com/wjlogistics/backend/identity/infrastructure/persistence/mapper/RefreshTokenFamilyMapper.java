package com.wjlogistics.backend.identity.infrastructure.persistence.mapper;

import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenFamilyJpaEntity;

import java.util.Objects;

/**
 * Converts refresh token families between domain and persistence.
 *
 * Domain invariants are enforced when restoring persisted state.
 */
public final class RefreshTokenFamilyMapper {

    private RefreshTokenFamilyMapper() {
    }

    public static RefreshTokenFamilyJpaEntity toEntity(
            RefreshTokenFamily family
    ) {

        Objects.requireNonNull(family, "family must not be null");

        return new RefreshTokenFamilyJpaEntity(
                family.getId(),
                family.getUserId(),
                family.getCreatedAt(),
                family.getExpiresAt(),
                family.getRevokedAt(),
                family.getRevocationReason()
        );
    }

    public static RefreshTokenFamily toDomain(
            RefreshTokenFamilyJpaEntity entity
    ) {

        Objects.requireNonNull(entity, "entity must not be null");

        return RefreshTokenFamily.restore(
                entity.getId(),
                entity.getUserId(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getRevokedAt(),
                entity.getRevocationReason()
        );
    }
}

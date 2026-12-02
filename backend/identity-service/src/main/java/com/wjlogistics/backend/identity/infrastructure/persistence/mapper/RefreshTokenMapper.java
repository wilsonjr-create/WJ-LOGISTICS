package com.wjlogistics.backend.identity.infrastructure.persistence.mapper;

import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenJpaEntity;

import java.util.Objects;

/**
 * Converts refresh tokens between domain and persistence.
 *
 * Only token hashes are mapped. Raw refresh tokens must never
 * be persisted by this mapper.
 *
 * Domain invariants are enforced when restoring persisted state.
 */
public final class RefreshTokenMapper {

    private RefreshTokenMapper() {
    }

    public static RefreshTokenJpaEntity toEntity(
            RefreshToken token
    ) {

        Objects.requireNonNull(token, "token must not be null");

        return new RefreshTokenJpaEntity(
                token.getId(),
                token.getFamilyId(),
                token.getTokenHash(),
                token.getCreatedAt(),
                token.getExpiresAt(),
                token.getConsumedAt()
        );
    }

    public static RefreshToken toDomain(
            RefreshTokenJpaEntity entity
    ) {

        Objects.requireNonNull(entity, "entity must not be null");

        return RefreshToken.restore(
                entity.getId(),
                entity.getFamilyId(),
                entity.getTokenHash(),
                entity.getCreatedAt(),
                entity.getExpiresAt(),
                entity.getConsumedAt()
        );
    }
}

package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRepository;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenJpaEntity;
import com.wjlogistics.backend.identity.infrastructure.persistence.mapper.RefreshTokenMapper;
import com.wjlogistics.backend.identity.infrastructure.persistence.repository.RefreshTokenJpaRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Connects the refresh token domain port to JPA persistence.
 *
 * Only canonical SHA-256 token hashes may be queried.
 *
 * Mutations and locking operations require an existing transaction.
 *
 * Lock acquisition order:
 * user, refresh token family, refresh token.
 */
@Repository
public class RefreshTokenPersistenceAdapter
        implements RefreshTokenRepository {

    private static final Pattern HASH_PATTERN =
            Pattern.compile("^[a-f0-9]{64}$");

    private final RefreshTokenJpaRepository repository;

    private final EntityManager entityManager;

    public RefreshTokenPersistenceAdapter(
            RefreshTokenJpaRepository repository,
            EntityManager entityManager
    ) {

        this.repository = Objects.requireNonNull(
                repository,
                "repository must not be null"
        );

        this.entityManager = Objects.requireNonNull(
                entityManager,
                "entityManager must not be null"
        );
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public RefreshToken save(
            RefreshToken token
    ) {

        Objects.requireNonNull(
                token,
                "token must not be null"
        );

        // A consumed token must never become unconsumed again.
        var current = findByIdForUpdate(token.getId());

        if (current.isPresent() && current.get().isConsumed()) {
            return current.get();
        }

        RefreshTokenJpaEntity entity =
                RefreshTokenMapper.toEntity(token);

        RefreshTokenJpaEntity persisted =
                repository.saveAndFlush(entity);

        entityManager.refresh(persisted);

        return RefreshTokenMapper.toDomain(persisted);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findById(
            UUID id
    ) {

        Objects.requireNonNull(
                id,
                "id must not be null"
        );

        return repository.findById(id)
                .map(RefreshTokenMapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findByTokenHash(
            String tokenHash
    ) {

        Objects.requireNonNull(
                tokenHash,
                "token hash must not be null"
        );

        if (!HASH_PATTERN.matcher(tokenHash).matches()) {

            throw new IllegalArgumentException(
                    "Invalid refresh token hash format"
            );
        }

        return repository.findByTokenHash(tokenHash)
                .map(RefreshTokenMapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<RefreshToken> findByIdForUpdate(
            UUID id
    ) {

        Objects.requireNonNull(
                id,
                "id must not be null"
        );

        return repository.findByIdForUpdate(id)
                .map(entity -> {

                    entityManager.refresh(
                            entity,
                            LockModeType.PESSIMISTIC_WRITE
                    );

                    return RefreshTokenMapper.toDomain(entity);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public List<RefreshToken> findByFamilyId(
            UUID familyId
    ) {

        Objects.requireNonNull(
                familyId,
                "family id must not be null"
        );

        return repository.findByFamilyId(familyId)
                .stream()
                .map(RefreshTokenMapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshToken> findUnconsumedByFamilyId(
            UUID familyId
    ) {

        Objects.requireNonNull(
                familyId,
                "family id must not be null"
        );

        return repository
                .findByFamilyIdAndConsumedAtIsNull(familyId)
                .map(RefreshTokenMapper::toDomain);
    }
}

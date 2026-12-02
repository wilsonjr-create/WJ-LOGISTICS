package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenFamilyJpaEntity;
import com.wjlogistics.backend.identity.infrastructure.persistence.mapper.RefreshTokenFamilyMapper;
import com.wjlogistics.backend.identity.infrastructure.persistence.repository.RefreshTokenFamilyJpaRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Connects the refresh token family domain port to JPA persistence.
 *
 * Mutations and locking operations require an existing transaction.
 * The application service is responsible for acquiring user locks
 * before family locks.
 */
@Repository
public class RefreshTokenFamilyPersistenceAdapter
        implements RefreshTokenFamilyRepository {

    private final RefreshTokenFamilyJpaRepository repository;

    private final EntityManager entityManager;

    public RefreshTokenFamilyPersistenceAdapter(
            RefreshTokenFamilyJpaRepository repository,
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
    public RefreshTokenFamily save(
            RefreshTokenFamily family
    ) {

        Objects.requireNonNull(
                family,
                "family must not be null"
        );

        // A revoked family must retain its original revocation state.
        var current = findByIdForUpdate(family.getId());

        if (current.isPresent() && current.get().isRevoked()) {
            return current.get();
        }

        RefreshTokenFamilyJpaEntity entity =
                RefreshTokenFamilyMapper.toEntity(family);

        RefreshTokenFamilyJpaEntity persisted =
                repository.saveAndFlush(entity);

        entityManager.refresh(persisted);

        return RefreshTokenFamilyMapper.toDomain(persisted);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RefreshTokenFamily> findById(
            UUID id
    ) {

        Objects.requireNonNull(id, "id must not be null");

        return repository.findById(id)
                .map(RefreshTokenFamilyMapper::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<RefreshTokenFamily> findByIdForUpdate(
            UUID id
    ) {

        Objects.requireNonNull(id, "id must not be null");

        return repository.findByIdForUpdate(id)
                .map(entity -> {

                    entityManager.refresh(
                            entity,
                            LockModeType.PESSIMISTIC_WRITE
                    );

                    return RefreshTokenFamilyMapper.toDomain(entity);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public List<RefreshTokenFamily> findByUserId(
            UUID userId
    ) {

        Objects.requireNonNull(
                userId,
                "userId must not be null"
        );

        return repository.findByUserId(userId)
                .stream()
                .map(RefreshTokenFamilyMapper::toDomain)
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<RefreshTokenFamily> findUnrevokedByUserIdForUpdate(
            UUID userId
    ) {

        Objects.requireNonNull(
                userId,
                "userId must not be null"
        );

        return repository.findUnrevokedByUserIdForUpdate(userId)
                .stream()
                .map(entity -> {

                    entityManager.refresh(
                            entity,
                            LockModeType.PESSIMISTIC_WRITE
                    );

                    return RefreshTokenFamilyMapper.toDomain(entity);
                })
                .filter(family -> !family.isRevoked())
                .toList();
    }
}

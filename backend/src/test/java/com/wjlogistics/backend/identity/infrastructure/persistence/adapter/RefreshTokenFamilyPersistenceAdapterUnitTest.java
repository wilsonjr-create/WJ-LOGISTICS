package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenFamilyJpaEntity;
import com.wjlogistics.backend.identity.infrastructure.persistence.mapper.RefreshTokenFamilyMapper;
import com.wjlogistics.backend.identity.infrastructure.persistence.repository.RefreshTokenFamilyJpaRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenFamilyPersistenceAdapterUnitTest {

    private static final UUID USER_ID =
            UUID.fromString("50000000-0000-4000-8000-000000000001");

    private static final UUID FAMILY_ID =
            UUID.fromString("60000000-0000-4000-8000-000000000001");

    private static final UUID SECOND_FAMILY_ID =
            UUID.fromString("60000000-0000-4000-8000-000000000002");

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T12:00:00.123456Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plus(7, ChronoUnit.DAYS);

    private static final Instant REVOKED_AT =
            CREATED_AT.plusSeconds(60);

    @Mock
    private RefreshTokenFamilyJpaRepository repository;

    @Mock
    private EntityManager entityManager;

    private RefreshTokenFamilyPersistenceAdapter adapter;

    @BeforeEach
    void setUp() {

        adapter = new RefreshTokenFamilyPersistenceAdapter(
                repository,
                entityManager
        );
    }

    private RefreshTokenFamily activeFamily(UUID id) {

        return RefreshTokenFamily.restore(
                id,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                null,
                null
        );
    }

    private RefreshTokenFamily revokedFamily(UUID id) {

        return RefreshTokenFamily.restore(
                id,
                USER_ID,
                CREATED_AT,
                EXPIRES_AT,
                REVOKED_AT,
                RefreshTokenRevocationReason.TOKEN_REUSE
        );
    }

    private void assertSameState(
            RefreshTokenFamily expected,
            RefreshTokenFamily actual
    ) {

        assertAll(
                () -> assertEquals(
                        expected.getId(),
                        actual.getId()
                ),
                () -> assertEquals(
                        expected.getUserId(),
                        actual.getUserId()
                ),
                () -> assertEquals(
                        expected.getCreatedAt(),
                        actual.getCreatedAt()
                ),
                () -> assertEquals(
                        expected.getExpiresAt(),
                        actual.getExpiresAt()
                ),
                () -> assertEquals(
                        expected.getRevokedAt(),
                        actual.getRevokedAt()
                ),
                () -> assertEquals(
                        expected.getRevocationReason(),
                        actual.getRevocationReason()
                )
        );
    }

    @Test
    void shouldSaveActiveFamily() {

        var family = activeFamily(FAMILY_ID);

        var persisted =
                RefreshTokenFamilyMapper.toEntity(family);

        when(repository.saveAndFlush(
                any(RefreshTokenFamilyJpaEntity.class)
        )).thenReturn(persisted);

        var result = adapter.save(family);

        assertSameState(family, result);

        var captor = org.mockito.ArgumentCaptor.forClass(
                RefreshTokenFamilyJpaEntity.class
        );

        var order = inOrder(repository, entityManager);

        order.verify(repository)
                .saveAndFlush(captor.capture());

        order.verify(entityManager)
                .refresh(persisted);

        assertSameState(
                family,
                RefreshTokenFamilyMapper.toDomain(
                        captor.getValue()
                )
        );
    }

    @Test
    void shouldSaveRevokedFamily() {

        var family = revokedFamily(FAMILY_ID);

        var persisted =
                RefreshTokenFamilyMapper.toEntity(family);

        when(repository.saveAndFlush(
                any(RefreshTokenFamilyJpaEntity.class)
        )).thenReturn(persisted);

        var result = adapter.save(family);

        assertSameState(family, result);

        assertTrue(result.isRevoked());

        var captor = org.mockito.ArgumentCaptor.forClass(
                RefreshTokenFamilyJpaEntity.class
        );

        var order = inOrder(repository, entityManager);

        order.verify(repository)
                .saveAndFlush(captor.capture());

        order.verify(entityManager)
                .refresh(persisted);

        assertSameState(
                family,
                RefreshTokenFamilyMapper.toDomain(
                        captor.getValue()
                )
        );
    }

    @Test
    void shouldReturnRefreshedPersistedState() {

        var family = activeFamily(FAMILY_ID);

        var persisted = mock(
                RefreshTokenFamilyJpaEntity.class
        );

        when(persisted.getId())
                .thenReturn(FAMILY_ID);

        when(persisted.getUserId())
                .thenReturn(USER_ID);

        when(persisted.getCreatedAt())
                .thenReturn(CREATED_AT);

        when(persisted.getExpiresAt())
                .thenReturn(EXPIRES_AT);

        when(repository.saveAndFlush(
                any(RefreshTokenFamilyJpaEntity.class)
        )).thenReturn(persisted);

        doAnswer(invocation -> {

            when(persisted.getRevokedAt())
                    .thenReturn(REVOKED_AT);

            when(persisted.getRevocationReason())
                    .thenReturn(
                            RefreshTokenRevocationReason.TOKEN_REUSE
                    );

            return null;

        }).when(entityManager).refresh(persisted);

        var result = adapter.save(family);

        assertTrue(result.isRevoked());

        assertEquals(
                REVOKED_AT,
                result.getRevokedAt()
        );

        assertEquals(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                result.getRevocationReason()
        );

        verify(entityManager).refresh(persisted);
    }

    @Test
    void shouldFindExistingFamilyById() {

        var family = activeFamily(FAMILY_ID);

        when(repository.findById(FAMILY_ID))
                .thenReturn(Optional.of(
                        RefreshTokenFamilyMapper.toEntity(family)
                ));

        var result = adapter.findById(FAMILY_ID)
                .orElseThrow();

        assertSameState(family, result);

        verify(repository).findById(FAMILY_ID);

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyForUnknownFamily() {

        when(repository.findById(FAMILY_ID))
                .thenReturn(Optional.empty());

        assertTrue(
                adapter.findById(FAMILY_ID).isEmpty()
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldRefreshFamilyWithPessimisticWriteLock() {

        var family = activeFamily(FAMILY_ID);

        var entity =
                RefreshTokenFamilyMapper.toEntity(family);

        when(repository.findByIdForUpdate(FAMILY_ID))
                .thenReturn(Optional.of(entity));

        var result = adapter.findByIdForUpdate(FAMILY_ID)
                .orElseThrow();

        assertSameState(family, result);

        var order = inOrder(repository, entityManager);

        order.verify(repository)
                .findByIdForUpdate(FAMILY_ID);

        order.verify(entityManager)
                .refresh(
                        entity,
                        LockModeType.PESSIMISTIC_WRITE
                );
    }

    @Test
    void shouldReturnEmptyWhenLockedFamilyDoesNotExist() {

        when(repository.findByIdForUpdate(FAMILY_ID))
                .thenReturn(Optional.empty());

        assertTrue(
                adapter.findByIdForUpdate(FAMILY_ID)
                        .isEmpty()
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldFindAllFamiliesByUser() {

        var first = activeFamily(FAMILY_ID);

        var second = revokedFamily(SECOND_FAMILY_ID);

        when(repository.findByUserId(USER_ID))
                .thenReturn(List.of(
                        RefreshTokenFamilyMapper.toEntity(first),
                        RefreshTokenFamilyMapper.toEntity(second)
                ));

        var result = adapter.findByUserId(USER_ID);

        assertEquals(2, result.size());

        assertSameState(first, result.get(0));

        assertSameState(second, result.get(1));

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyListForUserWithoutFamilies() {

        when(repository.findByUserId(USER_ID))
                .thenReturn(List.of());

        assertTrue(
                adapter.findByUserId(USER_ID).isEmpty()
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldRefreshAllLockedFamiliesInRepositoryOrder() {

        var first = RefreshTokenFamilyMapper.toEntity(
                activeFamily(FAMILY_ID)
        );

        var second = RefreshTokenFamilyMapper.toEntity(
                activeFamily(SECOND_FAMILY_ID)
        );

        when(repository.findUnrevokedByUserIdForUpdate(USER_ID))
                .thenReturn(List.of(first, second));

        var result =
                adapter.findUnrevokedByUserIdForUpdate(USER_ID);

        assertEquals(2, result.size());

        assertEquals(
                FAMILY_ID,
                result.get(0).getId()
        );

        assertEquals(
                SECOND_FAMILY_ID,
                result.get(1).getId()
        );

        var order = inOrder(repository, entityManager);

        order.verify(repository)
                .findUnrevokedByUserIdForUpdate(USER_ID);

        order.verify(entityManager)
                .refresh(
                        first,
                        LockModeType.PESSIMISTIC_WRITE
                );

        order.verify(entityManager)
                .refresh(
                        second,
                        LockModeType.PESSIMISTIC_WRITE
                );
    }

    @Test
    void shouldIncludeExpiredUnrevokedFamilies() {

        var family = activeFamily(FAMILY_ID);

        var entity =
                RefreshTokenFamilyMapper.toEntity(family);

        when(repository.findUnrevokedByUserIdForUpdate(USER_ID))
                .thenReturn(List.of(entity));

        var result =
                adapter.findUnrevokedByUserIdForUpdate(USER_ID);

        assertEquals(1, result.size());

        assertTrue(
                result.getFirst().isExpired(EXPIRES_AT)
        );

        assertFalse(result.getFirst().isRevoked());

        verify(entityManager).refresh(
                entity,
                LockModeType.PESSIMISTIC_WRITE
        );
    }

    @Test
    void shouldExcludeFamiliesRevokedAfterRefresh() {

        var active = RefreshTokenFamilyMapper.toEntity(
                activeFamily(FAMILY_ID)
        );

        var revoked = mock(
                RefreshTokenFamilyJpaEntity.class
        );

        when(revoked.getId())
                .thenReturn(SECOND_FAMILY_ID);

        when(revoked.getUserId())
                .thenReturn(USER_ID);

        when(revoked.getCreatedAt())
                .thenReturn(CREATED_AT);

        when(revoked.getExpiresAt())
                .thenReturn(EXPIRES_AT);

        doAnswer(invocation -> {

            when(revoked.getRevokedAt())
                    .thenReturn(REVOKED_AT);

            when(revoked.getRevocationReason())
                    .thenReturn(
                            RefreshTokenRevocationReason.TOKEN_REUSE
                    );

            return null;

        }).when(entityManager).refresh(
                revoked,
                LockModeType.PESSIMISTIC_WRITE
        );

        doNothing().when(entityManager).refresh(
                active,
                LockModeType.PESSIMISTIC_WRITE
        );

        when(repository.findUnrevokedByUserIdForUpdate(USER_ID))
                .thenReturn(List.of(active, revoked));

        var result =
                adapter.findUnrevokedByUserIdForUpdate(USER_ID);

        assertEquals(1, result.size());

        assertEquals(
                FAMILY_ID,
                result.getFirst().getId()
        );

        verify(entityManager).refresh(
                active,
                LockModeType.PESSIMISTIC_WRITE
        );

        verify(entityManager).refresh(
                revoked,
                LockModeType.PESSIMISTIC_WRITE
        );
    }

    @Test
    void shouldReturnEmptyListWhenNoUnrevokedFamiliesExist() {

        when(repository.findUnrevokedByUserIdForUpdate(USER_ID))
                .thenReturn(List.of());

        assertTrue(
                adapter.findUnrevokedByUserIdForUpdate(USER_ID)
                        .isEmpty()
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldPropagatePersistenceFailure() {

        var family = activeFamily(FAMILY_ID);

        var failure = new DataIntegrityViolationException(
                "Simulated integrity violation"
        );

        when(repository.saveAndFlush(
                any(RefreshTokenFamilyJpaEntity.class)
        )).thenThrow(failure);

        var result = assertThrows(
                DataIntegrityViolationException.class,
                () -> adapter.save(family)
        );

        assertSame(failure, result);

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldRejectNullRepository() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenFamilyPersistenceAdapter(
                        null,
                        entityManager
                )
        );
    }

    @Test
    void shouldRejectNullEntityManager() {

        assertThrows(
                NullPointerException.class,
                () -> new RefreshTokenFamilyPersistenceAdapter(
                        repository,
                        null
                )
        );
    }

    @Test
    void shouldRejectNullFamily() {

        assertThrows(
                NullPointerException.class,
                () -> adapter.save(null)
        );

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullIdDuringLookup() {

        assertThrows(
                NullPointerException.class,
                () -> adapter.findById(null)
        );

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullIdDuringLockedLookup() {

        assertThrows(
                NullPointerException.class,
                () -> adapter.findByIdForUpdate(null)
        );

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullUserDuringLookup() {

        assertThrows(
                NullPointerException.class,
                () -> adapter.findByUserId(null)
        );

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullUserDuringLockedLookup() {

        assertThrows(
                NullPointerException.class,
                () -> adapter.findUnrevokedByUserIdForUpdate(null)
        );

        verifyNoInteractions(repository, entityManager);
    }


    @Test
    void shouldPreserveRevokedFamilyWhenSavingStaleState() {

        var original = revokedFamily(FAMILY_ID);
        var persisted = RefreshTokenFamilyMapper.toEntity(original);

        when(repository.findByIdForUpdate(FAMILY_ID))
                .thenReturn(Optional.of(persisted));

        assertSameState(
                original,
                adapter.save(activeFamily(FAMILY_ID))
        );

        verify(entityManager).refresh(
                persisted,
                LockModeType.PESSIMISTIC_WRITE
        );

        verify(repository, never())
                .saveAndFlush(any(RefreshTokenFamilyJpaEntity.class));
    }

    @Test
    void shouldPreserveFirstRevocationMetadataDuringSave() {

        var original = revokedFamily(FAMILY_ID);
        var persisted = RefreshTokenFamilyMapper.toEntity(original);

        var stale = activeFamily(FAMILY_ID);

        stale.revoke(
                RefreshTokenRevocationReason.LOGOUT,
                REVOKED_AT.plusSeconds(30)
        );

        when(repository.findByIdForUpdate(FAMILY_ID))
                .thenReturn(Optional.of(persisted));

        assertSameState(original, adapter.save(stale));

        verify(repository, never())
                .saveAndFlush(any(RefreshTokenFamilyJpaEntity.class));
    }

    @Test
    void shouldAllowFirstRevocationOfExistingFamily() {

        var original = revokedFamily(FAMILY_ID);

        var current = RefreshTokenFamilyMapper.toEntity(
                activeFamily(FAMILY_ID)
        );

        var persisted = RefreshTokenFamilyMapper.toEntity(original);

        when(repository.findByIdForUpdate(FAMILY_ID))
                .thenReturn(Optional.of(current));

        when(repository.saveAndFlush(
                any(RefreshTokenFamilyJpaEntity.class)
        )).thenReturn(persisted);

        assertSameState(original, adapter.save(original));

        var captor = org.mockito.ArgumentCaptor.forClass(
                RefreshTokenFamilyJpaEntity.class
        );

        var order = inOrder(repository, entityManager);

        order.verify(repository).findByIdForUpdate(FAMILY_ID);

        order.verify(entityManager).refresh(
                current,
                LockModeType.PESSIMISTIC_WRITE
        );

        order.verify(repository).saveAndFlush(captor.capture());

        order.verify(entityManager).refresh(persisted);

        assertSameState(
                original,
                RefreshTokenFamilyMapper.toDomain(captor.getValue())
        );
    }
}

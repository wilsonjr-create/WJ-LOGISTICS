package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.security.RefreshToken;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.RefreshTokenJpaEntity;
import com.wjlogistics.backend.identity.infrastructure.persistence.mapper.RefreshTokenMapper;
import com.wjlogistics.backend.identity.infrastructure.persistence.repository.RefreshTokenJpaRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenPersistenceAdapterUnitTest {

    private static final UUID TOKEN_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static final UUID FAMILY_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000002");

    private static final String HASH = "a".repeat(64);

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plusSeconds(3600);

    private static final Instant CONSUMED_AT =
            CREATED_AT.plusSeconds(60);

    @Mock
    private RefreshTokenJpaRepository repository;

    @Mock
    private EntityManager entityManager;

    private RefreshTokenPersistenceAdapter adapter;

    @BeforeEach
    void setUp() {
        adapter = new RefreshTokenPersistenceAdapter(
                repository,
                entityManager
        );
    }

    private RefreshToken token(Instant consumedAt) {
        return RefreshToken.restore(
                TOKEN_ID,
                FAMILY_ID,
                HASH,
                CREATED_AT,
                EXPIRES_AT,
                consumedAt
        );
    }

    private RefreshTokenJpaEntity entity(Instant consumedAt) {
        return RefreshTokenMapper.toEntity(token(consumedAt));
    }

    private void assertToken(
            RefreshToken actual,
            Instant consumedAt
    ) {
        assertThat(actual)
                .usingRecursiveComparison()
                .isEqualTo(token(consumedAt));
    }

    @Test
    void shouldSaveUnconsumedToken() {
        var persisted = entity(null);

        when(repository.saveAndFlush(any(RefreshTokenJpaEntity.class)))
                .thenReturn(persisted);

        assertToken(adapter.save(token(null)), null);

        var order = inOrder(repository, entityManager);

        order.verify(repository)
                .saveAndFlush(any(RefreshTokenJpaEntity.class));

        order.verify(entityManager).refresh(persisted);
    }

    @Test
    void shouldSaveConsumedToken() {
        var persisted = entity(CONSUMED_AT);

        when(repository.saveAndFlush(any(RefreshTokenJpaEntity.class)))
                .thenReturn(persisted);

        assertToken(
                adapter.save(token(CONSUMED_AT)),
                CONSUMED_AT
        );

        verify(entityManager).refresh(persisted);
    }

    @Test
    void shouldReturnPersistedStateAfterSave() {
        var persisted = entity(CONSUMED_AT);

        when(repository.saveAndFlush(any(RefreshTokenJpaEntity.class)))
                .thenReturn(persisted);

        assertToken(
                adapter.save(token(null)),
                CONSUMED_AT
        );

        verify(entityManager).refresh(persisted);
    }

    @Test
    void shouldFindTokenById() {
        when(repository.findById(TOKEN_ID))
                .thenReturn(Optional.of(entity(null)));

        assertToken(
                adapter.findById(TOKEN_ID).orElseThrow(),
                null
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyWhenIdDoesNotExist() {
        when(repository.findById(TOKEN_ID))
                .thenReturn(Optional.empty());

        assertThat(adapter.findById(TOKEN_ID)).isEmpty();

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldFindTokenByHash() {
        when(repository.findByTokenHash(HASH))
                .thenReturn(Optional.of(entity(null)));

        assertToken(
                adapter.findByTokenHash(HASH).orElseThrow(),
                null
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyWhenHashDoesNotExist() {
        when(repository.findByTokenHash(HASH))
                .thenReturn(Optional.empty());

        assertThat(adapter.findByTokenHash(HASH)).isEmpty();

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldFindConsumedTokenByHash() {
        when(repository.findByTokenHash(HASH))
                .thenReturn(Optional.of(entity(CONSUMED_AT)));

        assertToken(
                adapter.findByTokenHash(HASH).orElseThrow(),
                CONSUMED_AT
        );
    }

    @Test
    void shouldReturnExpiredTokenByHash() {
        when(repository.findByTokenHash(HASH))
                .thenReturn(Optional.of(entity(null)));

        var result = adapter.findByTokenHash(HASH).orElseThrow();

        assertThat(result.isUsable(EXPIRES_AT.plusSeconds(1)))
                .isFalse();

        assertToken(result, null);
    }

    @Test
    void shouldFindTokenForUpdate() {
        var persisted = entity(null);

        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.of(persisted));

        assertToken(
                adapter.findByIdForUpdate(TOKEN_ID).orElseThrow(),
                null
        );

        var order = inOrder(repository, entityManager);

        order.verify(repository).findByIdForUpdate(TOKEN_ID);

        order.verify(entityManager).refresh(
                persisted,
                LockModeType.PESSIMISTIC_WRITE
        );
    }

    @Test
    void shouldReturnEmptyWhenLockedTokenDoesNotExist() {
        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.empty());

        assertThat(adapter.findByIdForUpdate(TOKEN_ID))
                .isEmpty();

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnConsumedStateFromLockedToken() {
        var persisted = entity(CONSUMED_AT);

        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.of(persisted));

        assertToken(
                adapter.findByIdForUpdate(TOKEN_ID).orElseThrow(),
                CONSUMED_AT
        );

        verify(entityManager).refresh(
                persisted,
                LockModeType.PESSIMISTIC_WRITE
        );
    }

    @Test
    void shouldReturnCompleteFamilyHistory() {
        var previous = RefreshToken.restore(
                UUID.randomUUID(),
                FAMILY_ID,
                "b".repeat(64),
                CREATED_AT.minusSeconds(120),
                EXPIRES_AT,
                CREATED_AT
        );

        when(repository.findByFamilyId(FAMILY_ID))
                .thenReturn(List.of(
                        RefreshTokenMapper.toEntity(previous),
                        entity(null)
                ));

        var result = adapter.findByFamilyId(FAMILY_ID);

        assertThat(result).hasSize(2);

        assertThat(result.get(0))
                .usingRecursiveComparison()
                .isEqualTo(previous);

        assertToken(result.get(1), null);

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyFamilyHistory() {
        when(repository.findByFamilyId(FAMILY_ID))
                .thenReturn(List.of());

        assertThat(adapter.findByFamilyId(FAMILY_ID))
                .isEmpty();

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldFindUnconsumedTokenByFamilyId() {
        when(repository.findByFamilyIdAndConsumedAtIsNull(FAMILY_ID))
                .thenReturn(Optional.of(entity(null)));

        assertToken(
                adapter.findUnconsumedByFamilyId(FAMILY_ID)
                        .orElseThrow(),
                null
        );

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyWhenFamilyHasNoUnconsumedToken() {
        when(repository.findByFamilyIdAndConsumedAtIsNull(FAMILY_ID))
                .thenReturn(Optional.empty());

        assertThat(adapter.findUnconsumedByFamilyId(FAMILY_ID))
                .isEmpty();

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnExpiredUnconsumedToken() {
        when(repository.findByFamilyIdAndConsumedAtIsNull(FAMILY_ID))
                .thenReturn(Optional.of(entity(null)));

        var result = adapter.findUnconsumedByFamilyId(FAMILY_ID)
                .orElseThrow();

        assertThat(result.isUsable(EXPIRES_AT.plusSeconds(1)))
                .isFalse();

        assertToken(result, null);
    }

    @Test
    void shouldPropagatePersistenceFailure() {
        var failure = new IllegalStateException("Persistence failure");

        when(repository.saveAndFlush(any(RefreshTokenJpaEntity.class)))
                .thenThrow(failure);

        assertThatThrownBy(() -> adapter.save(token(null)))
                .isSameAs(failure);

        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldPropagateRefreshFailureAfterSave() {
        var persisted = entity(null);
        var failure = new IllegalStateException("Refresh failure");

        when(repository.saveAndFlush(any(RefreshTokenJpaEntity.class)))
                .thenReturn(persisted);

        doThrow(failure).when(entityManager).refresh(persisted);

        assertThatThrownBy(() -> adapter.save(token(null)))
                .isSameAs(failure);
    }

    @Test
    void shouldPropagateLockedRefreshFailure() {
        var persisted = entity(null);
        var failure = new IllegalStateException("Lock failure");

        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.of(persisted));

        doThrow(failure).when(entityManager).refresh(
                persisted,
                LockModeType.PESSIMISTIC_WRITE
        );

        assertThatThrownBy(() -> adapter.findByIdForUpdate(TOKEN_ID))
                .isSameAs(failure);
    }

    @Test
    void shouldRejectNullRepository() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new RefreshTokenPersistenceAdapter(
                                null,
                                entityManager
                        ))
                .withMessage("repository must not be null");
    }

    @Test
    void shouldRejectNullEntityManager() {
        assertThatNullPointerException()
                .isThrownBy(() ->
                        new RefreshTokenPersistenceAdapter(
                                repository,
                                null
                        ))
                .withMessage("entityManager must not be null");
    }

    @Test
    void shouldRejectNullToken() {
        assertThatNullPointerException()
                .isThrownBy(() -> adapter.save(null))
                .withMessage("token must not be null");

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullId() {
        assertThatNullPointerException()
                .isThrownBy(() -> adapter.findById(null))
                .withMessage("id must not be null");

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullLockedId() {
        assertThatNullPointerException()
                .isThrownBy(() -> adapter.findByIdForUpdate(null))
                .withMessage("id must not be null");

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectNullHash() {
        assertThatNullPointerException()
                .isThrownBy(() -> adapter.findByTokenHash(null))
                .withMessage("token hash must not be null");

        verifyNoInteractions(repository, entityManager);
    }

    private void assertInvalidHash(String hash) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> adapter.findByTokenHash(hash))
                .withMessage("Invalid refresh token hash format");

        verifyNoInteractions(repository, entityManager);
    }

    @Test
    void shouldRejectEmptyHash() {
        assertInvalidHash("");
    }

    @Test
    void shouldRejectUppercaseHash() {
        assertInvalidHash("A".repeat(64));
    }

    @Test
    void shouldRejectNonHexadecimalHash() {
        assertInvalidHash("g".repeat(64));
    }

    @Test
    void shouldRejectShortHash() {
        assertInvalidHash("a".repeat(63));
    }

    @Test
    void shouldRejectLongHash() {
        assertInvalidHash("a".repeat(65));
    }

    @Test
    void shouldRejectHashContainingWhitespace() {
        assertInvalidHash("a".repeat(63) + " ");
    }

    @Test
    void shouldRejectHashContainingNewline() {
        assertInvalidHash(HASH + "\n");
    }

    @Test
    void shouldRejectNullFamilyIds() {
        assertThatNullPointerException()
                .isThrownBy(() -> adapter.findByFamilyId(null))
                .withMessage("family id must not be null");

        assertThatNullPointerException()
                .isThrownBy(() ->
                        adapter.findUnconsumedByFamilyId(null))
                .withMessage("family id must not be null");

        verifyNoInteractions(repository, entityManager);
    }


    @Test
    void shouldPreserveConsumedTokenWhenSavingStaleState() {

        var persisted = entity(CONSUMED_AT);

        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.of(persisted));

        assertToken(adapter.save(token(null)), CONSUMED_AT);

        verify(entityManager).refresh(
                persisted,
                LockModeType.PESSIMISTIC_WRITE
        );

        verify(repository, never())
                .saveAndFlush(any(RefreshTokenJpaEntity.class));
    }

    @Test
    void shouldPreserveFirstConsumptionTimestampDuringSave() {

        var persisted = entity(CONSUMED_AT);

        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.of(persisted));

        assertToken(
                adapter.save(token(CONSUMED_AT.plusSeconds(30))),
                CONSUMED_AT
        );

        verify(repository, never())
                .saveAndFlush(any(RefreshTokenJpaEntity.class));
    }

    @Test
    void shouldAllowFirstConsumptionOfExistingToken() {

        var current = entity(null);
        var persisted = entity(CONSUMED_AT);

        when(repository.findByIdForUpdate(TOKEN_ID))
                .thenReturn(Optional.of(current));

        when(repository.saveAndFlush(any(RefreshTokenJpaEntity.class)))
                .thenReturn(persisted);

        assertToken(
                adapter.save(token(CONSUMED_AT)),
                CONSUMED_AT
        );

        var captor = org.mockito.ArgumentCaptor.forClass(
                RefreshTokenJpaEntity.class
        );

        var order = inOrder(repository, entityManager);

        order.verify(repository).findByIdForUpdate(TOKEN_ID);

        order.verify(entityManager).refresh(
                current,
                LockModeType.PESSIMISTIC_WRITE
        );

        order.verify(repository).saveAndFlush(captor.capture());

        order.verify(entityManager).refresh(persisted);

        assertToken(
                RefreshTokenMapper.toDomain(captor.getValue()),
                CONSUMED_AT
        );
    }
}

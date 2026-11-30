package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.security.*;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Testcontainers
class RefreshTokenTransactionTest
        extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_refresh_tx_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    private static final Instant START =
            Instant.parse("2026-01-01T10:00:00.123456Z");

    private static final Instant END = START.plusSeconds(3600);
    private static final Instant USED = START.plusSeconds(60);

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenFamilyRepository families;

    @Autowired
    private RefreshTokenRepository tokens;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private TransactionTemplate tx() {
        var template = new TransactionTemplate(transactionManager);
        template.setTimeout(15);
        return template;
    }

    private String hash() {
        return UUID.randomUUID().toString().replace("-", "")
                + UUID.randomUUID().toString().replace("-", "");
    }

    private UUID createUser() {
        var user = new User(
                "Transaction Test",
                UUID.randomUUID() + "@example.com",
                "test-password-hash",
                UserRole.MANAGER
        );

        user.activate();

        return users.save(user).getId();
    }

    private RefreshTokenFamily createFamily(UUID userId) {
        users.findByIdForUpdate(userId).orElseThrow();

        return families.save(new RefreshTokenFamily(
                userId,
                START,
                START.plusSeconds(86400)
        ));
    }

    private RefreshToken createToken(RefreshTokenFamily family) {
        families.findByIdForUpdate(family.getId()).orElseThrow();

        return tokens.save(new RefreshToken(
                family.getId(),
                hash(),
                START,
                END
        ));
    }

    @Test
    void shouldRequireTransactionToSaveFamily() {
        var family = new RefreshTokenFamily(
                UUID.randomUUID(), START, END
        );

        assertThatThrownBy(() -> families.save(family))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldRequireTransactionToSaveToken() {
        var token = new RefreshToken(
                UUID.randomUUID(), hash(), START, END
        );

        assertThatThrownBy(() -> tokens.save(token))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldRequireTransactionToLockFamily() {
        assertThatThrownBy(() ->
                families.findByIdForUpdate(UUID.randomUUID()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldRequireTransactionToLockToken() {
        assertThatThrownBy(() ->
                tokens.findByIdForUpdate(UUID.randomUUID()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldRequireTransactionToLockUserFamilies() {
        assertThatThrownBy(() ->
                families.findUnrevokedByUserIdForUpdate(UUID.randomUUID()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void shouldRollbackFamilyAndTokenCreation() {

        UUID userId = createUser();

        var ids = tx().execute(status -> {
            var family = createFamily(userId);
            var token = createToken(family);

            status.setRollbackOnly();

            return new UUID[]{family.getId(), token.getId()};
        });

        assertThat(ids).isNotNull();

        assertThat(families.findById(ids[0])).isEmpty();
        assertThat(tokens.findById(ids[1])).isEmpty();
        assertThat(families.findByUserId(userId)).isEmpty();
    }

    @Test
    void shouldRollbackTokenConsumptionAndReplacement() {

        UUID userId = createUser();

        var original = tx().execute(status ->
                createToken(createFamily(userId))
        );

        assertThat(original).isNotNull();

        var replacementId = tx().execute(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            var family = families.findByIdForUpdate(
                    original.getFamilyId()
            ).orElseThrow();

            var locked = tokens.findByIdForUpdate(
                    original.getId()
            ).orElseThrow();

            locked.consume(USED);

            tokens.save(locked);

            var replacement = tokens.save(new RefreshToken(
                    family.getId(), hash(), USED, END
            ));

            status.setRollbackOnly();

            return replacement.getId();
        });

        assertThat(replacementId).isNotNull();

        var restored = tokens.findById(original.getId())
                .orElseThrow();

        assertThat(restored.isConsumed()).isFalse();
        assertThat(restored.getConsumedAt()).isNull();
        assertThat(restored.isUsable(USED)).isTrue();

        assertThat(tokens.findById(replacementId)).isEmpty();

        assertThat(tokens.findByFamilyId(original.getFamilyId()))
                .hasSize(1);

        assertThat(tokens.findUnconsumedByFamilyId(original.getFamilyId()))
                .isPresent()
                .get()
                .extracting(token -> token.getId())
                .isEqualTo(original.getId());
    }

    @Test
    void shouldRollbackFamilyRevocation() {

        UUID userId = createUser();

        var original = tx().execute(status ->
                createFamily(userId)
        );

        assertThat(original).isNotNull();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            var locked = families.findByIdForUpdate(
                    original.getId()
            ).orElseThrow();

            locked.revoke(
                    RefreshTokenRevocationReason.LOGOUT,
                    USED
            );

            families.save(locked);

            status.setRollbackOnly();
        });

        var restored = families.findById(original.getId())
                .orElseThrow();

        assertThat(restored.isRevoked()).isFalse();
        assertThat(restored.getRevokedAt()).isNull();
        assertThat(restored.getRevocationReason()).isNull();
        assertThat(restored.isActive(USED)).isTrue();
    }


    private void await(java.util.concurrent.CountDownLatch latch) {
        try {
            if (!latch.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent operation timed out");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    @Test
    void shouldSerializeConcurrentTokenConsumption() throws Exception {

        UUID userId = createUser();

        var original = java.util.Objects.requireNonNull(
                tx().execute(status -> createToken(createFamily(userId)))
        );

        var acquired = new java.util.concurrent.CountDownLatch(1);
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);

        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);

        try {
            var first = executor.submit(() ->
                    tx().executeWithoutResult(status -> {

                        users.findByIdForUpdate(userId).orElseThrow();

                        families.findByIdForUpdate(original.getFamilyId())
                                .orElseThrow();

                        var locked = tokens.findByIdForUpdate(original.getId())
                                .orElseThrow();

                        locked.consume(USED);
                        tokens.save(locked);

                        acquired.countDown();
                        await(release);
                    })
            );

            await(acquired);

            var second = executor.submit(() ->
                    tx().execute(status -> {

                        started.countDown();

                        users.findByIdForUpdate(userId).orElseThrow();

                        families.findByIdForUpdate(original.getFamilyId())
                                .orElseThrow();

                        var locked = tokens.findByIdForUpdate(original.getId())
                                .orElseThrow();

                        assertThat(locked.isConsumed()).isTrue();

                        assertThatThrownBy(() ->
                                locked.consume(USED.plusSeconds(1)))
                                .isInstanceOf(IllegalStateException.class);

                        return locked.getConsumedAt();
                    })
            );

            await(started);

            org.junit.jupiter.api.Assertions.assertThrows(
                    java.util.concurrent.TimeoutException.class,
                    () -> second.get(1, java.util.concurrent.TimeUnit.SECONDS)
            );

            release.countDown();

            first.get(10, java.util.concurrent.TimeUnit.SECONDS);

            assertThat(second.get(10, java.util.concurrent.TimeUnit.SECONDS))
                    .isEqualTo(USED);

            assertThat(tokens.findById(original.getId())
                    .orElseThrow().getConsumedAt())
                    .isEqualTo(USED);

        } finally {
            release.countDown();
            executor.shutdownNow();

            if (!executor.awaitTermination(
                    20, java.util.concurrent.TimeUnit.SECONDS)) {
                throw new IllegalStateException("Executor did not terminate");
            }
        }
    }

    @Test
    void shouldSerializeConcurrentFamilyRevocation() throws Exception {

        UUID userId = createUser();

        var original = java.util.Objects.requireNonNull(
                tx().execute(status -> createFamily(userId))
        );

        var acquired = new java.util.concurrent.CountDownLatch(1);
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);

        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);

        try {
            var first = executor.submit(() ->
                    tx().executeWithoutResult(status -> {

                        users.findByIdForUpdate(userId).orElseThrow();

                        var locked = families.findByIdForUpdate(original.getId())
                                .orElseThrow();

                        locked.revoke(
                                RefreshTokenRevocationReason.LOGOUT,
                                USED
                        );

                        families.save(locked);

                        acquired.countDown();
                        await(release);
                    })
            );

            await(acquired);

            var second = executor.submit(() ->
                    tx().execute(status -> {

                        started.countDown();

                        users.findByIdForUpdate(userId).orElseThrow();

                        var locked = families.findByIdForUpdate(original.getId())
                                .orElseThrow();

                        assertThat(locked.isRevoked()).isTrue();

                        locked.revoke(
                                RefreshTokenRevocationReason.TOKEN_REUSE,
                                USED.plusSeconds(1)
                        );

                        return families.save(locked);
                    })
            );

            await(started);

            org.junit.jupiter.api.Assertions.assertThrows(
                    java.util.concurrent.TimeoutException.class,
                    () -> second.get(1, java.util.concurrent.TimeUnit.SECONDS)
            );

            release.countDown();

            first.get(10, java.util.concurrent.TimeUnit.SECONDS);

            var restored = second.get(
                    10, java.util.concurrent.TimeUnit.SECONDS
            );

            assertThat(restored).isNotNull();

            assertThat(restored.getRevokedAt()).isEqualTo(USED);

            assertThat(restored.getRevocationReason())
                    .isEqualTo(RefreshTokenRevocationReason.LOGOUT);

            var persisted = families.findById(original.getId())
                    .orElseThrow();

            assertThat(persisted.getRevokedAt()).isEqualTo(USED);

            assertThat(persisted.getRevocationReason())
                    .isEqualTo(RefreshTokenRevocationReason.LOGOUT);

        } finally {
            release.countDown();
            executor.shutdownNow();

            if (!executor.awaitTermination(
                    20, java.util.concurrent.TimeUnit.SECONDS)) {
                throw new IllegalStateException("Executor did not terminate");
            }
        }
    }


    private void assertIndependentRowLock(
            Runnable firstLock,
            Runnable secondLock
    ) throws Exception {

        var acquired = new java.util.concurrent.CountDownLatch(1);
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);

        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);

        try {

            var first = executor.submit(() ->
                    tx().executeWithoutResult(status -> {

                        firstLock.run();

                        acquired.countDown();

                        await(release);
                    })
            );

            await(acquired);

            var second = executor.submit(() ->
                    tx().executeWithoutResult(status -> {

                        started.countDown();

                        secondLock.run();
                    })
            );

            await(started);

            org.junit.jupiter.api.Assertions.assertThrows(
                    java.util.concurrent.TimeoutException.class,
                    () -> second.get(
                            1,
                            java.util.concurrent.TimeUnit.SECONDS
                    )
            );

            release.countDown();

            first.get(
                    10,
                    java.util.concurrent.TimeUnit.SECONDS
            );

            second.get(
                    10,
                    java.util.concurrent.TimeUnit.SECONDS
            );

        } finally {

            release.countDown();

            executor.shutdownNow();

            if (!executor.awaitTermination(
                    20,
                    java.util.concurrent.TimeUnit.SECONDS
            )) {
                throw new IllegalStateException(
                        "Executor did not terminate"
                );
            }
        }
    }

    @Test
    void shouldAcquireIndependentFamilyRowLock() throws Exception {

        UUID userId = createUser();

        var family = java.util.Objects.requireNonNull(
                tx().execute(status -> createFamily(userId))
        );

        Runnable lock = () ->
                families.findByIdForUpdate(family.getId())
                        .orElseThrow();

        assertIndependentRowLock(lock, lock);
    }

    @Test
    void shouldAcquireIndependentTokenRowLock() throws Exception {

        UUID userId = createUser();

        var token = java.util.Objects.requireNonNull(
                tx().execute(status ->
                        createToken(createFamily(userId))
                )
        );

        Runnable lock = () ->
                tokens.findByIdForUpdate(token.getId())
                        .orElseThrow();

        assertIndependentRowLock(lock, lock);
    }

    @Test
    void shouldAcquireRowLocksForUnrevokedUserFamilies()
            throws Exception {

        UUID userId = createUser();

        var first = java.util.Objects.requireNonNull(
                tx().execute(status -> createFamily(userId))
        );

        var second = java.util.Objects.requireNonNull(
                tx().execute(status -> createFamily(userId))
        );

        Runnable bulkLock = () -> {

            var locked = families
                    .findUnrevokedByUserIdForUpdate(userId);

            assertThat(locked)
                    .extracting(family -> family.getId())
                    .containsExactlyInAnyOrder(
                            first.getId(),
                            second.getId()
                    );
        };

        assertIndependentRowLock(
                bulkLock,
                () -> families.findByIdForUpdate(first.getId())
                        .orElseThrow()
        );

        assertIndependentRowLock(
                bulkLock,
                () -> families.findByIdForUpdate(second.getId())
                        .orElseThrow()
        );
    }


    @Test
    void shouldNotRestoreConsumedTokenFromStaleState() {

        UUID userId = createUser();

        var original = java.util.Objects.requireNonNull(
                tx().execute(status ->
                        createToken(createFamily(userId))
                )
        );

        var stale = tokens.findById(original.getId())
                .orElseThrow();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(original.getFamilyId())
                    .orElseThrow();

            var current = tokens.findByIdForUpdate(original.getId())
                    .orElseThrow();

            current.consume(USED);

            tokens.save(current);
        });

        assertThat(stale.isConsumed()).isFalse();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(original.getFamilyId())
                    .orElseThrow();

            tokens.findByIdForUpdate(original.getId())
                    .orElseThrow();

            tokens.save(stale);
        });

        var persisted = tokens.findById(original.getId())
                .orElseThrow();

        assertThat(persisted.isConsumed()).isTrue();

        assertThat(persisted.getConsumedAt()).isEqualTo(USED);

        assertThat(persisted.isUsable(USED)).isFalse();
    }

    @Test
    void shouldPreserveOriginalConsumptionTimestamp() {

        UUID userId = createUser();

        var original = java.util.Objects.requireNonNull(
                tx().execute(status ->
                        createToken(createFamily(userId))
                )
        );

        var stale = tokens.findById(original.getId())
                .orElseThrow();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(original.getFamilyId())
                    .orElseThrow();

            var current = tokens.findByIdForUpdate(original.getId())
                    .orElseThrow();

            current.consume(USED);

            tokens.save(current);
        });

        stale.consume(USED.plusSeconds(30));

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(original.getFamilyId())
                    .orElseThrow();

            tokens.findByIdForUpdate(original.getId())
                    .orElseThrow();

            tokens.save(stale);
        });

        assertThat(tokens.findById(original.getId())
                .orElseThrow().getConsumedAt())
                .isEqualTo(USED);
    }

    @Test
    void shouldNotRestoreRevokedFamilyFromStaleState() {

        UUID userId = createUser();

        var original = java.util.Objects.requireNonNull(
                tx().execute(status -> createFamily(userId))
        );

        var stale = families.findById(original.getId())
                .orElseThrow();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            var current = families.findByIdForUpdate(original.getId())
                    .orElseThrow();

            current.revoke(
                    RefreshTokenRevocationReason.LOGOUT,
                    USED
            );

            families.save(current);
        });

        assertThat(stale.isRevoked()).isFalse();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(original.getId())
                    .orElseThrow();

            families.save(stale);
        });

        var persisted = families.findById(original.getId())
                .orElseThrow();

        assertThat(persisted.isRevoked()).isTrue();

        assertThat(persisted.getRevokedAt()).isEqualTo(USED);

        assertThat(persisted.getRevocationReason())
                .isEqualTo(RefreshTokenRevocationReason.LOGOUT);

        assertThat(persisted.isActive(USED)).isFalse();
    }

    @Test
    void shouldPreserveOriginalFamilyRevocationMetadata() {

        UUID userId = createUser();

        var original = java.util.Objects.requireNonNull(
                tx().execute(status -> createFamily(userId))
        );

        var stale = families.findById(original.getId())
                .orElseThrow();

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            var current = families.findByIdForUpdate(original.getId())
                    .orElseThrow();

            current.revoke(
                    RefreshTokenRevocationReason.LOGOUT,
                    USED
            );

            families.save(current);
        });

        stale.revoke(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                USED.plusSeconds(30)
        );

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(original.getId())
                    .orElseThrow();

            families.save(stale);
        });

        var persisted = families.findById(original.getId())
                .orElseThrow();

        assertThat(persisted.getRevokedAt()).isEqualTo(USED);

        assertThat(persisted.getRevocationReason())
                .isEqualTo(RefreshTokenRevocationReason.LOGOUT);
    }


    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private RefreshToken createCommittedConsumedToken() {

        UUID userId = createUser();

        return java.util.Objects.requireNonNull(
                tx().execute(status -> {

                    var family = createFamily(userId);
                    var token = createToken(family);

                    var locked = tokens.findByIdForUpdate(
                            token.getId()
                    ).orElseThrow();

                    locked.consume(USED);

                    return tokens.save(locked);
                })
        );
    }

    private RefreshTokenFamily createCommittedRevokedFamily() {

        UUID userId = createUser();

        return java.util.Objects.requireNonNull(
                tx().execute(status -> {

                    var family = createFamily(userId);

                    var locked = families.findByIdForUpdate(
                            family.getId()
                    ).orElseThrow();

                    locked.revoke(
                            RefreshTokenRevocationReason.LOGOUT,
                            USED
                    );

                    return families.save(locked);
                })
        );
    }

    private void assertSqlStateProtection(
            String sql,
            UUID id,
            String message
    ) {

        assertThatThrownBy(() ->
                tx().executeWithoutResult(status ->
                        jdbc.update(sql, id)
                ))
                .isInstanceOf(
                        org.springframework.dao.DataIntegrityViolationException.class
                )
                .hasStackTraceContaining(message);
    }

    private void assertOriginalConsumption(UUID id) {

        var persisted = tokens.findById(id).orElseThrow();

        assertThat(persisted.isConsumed()).isTrue();
        assertThat(persisted.getConsumedAt()).isEqualTo(USED);
    }

    private void assertOriginalRevocation(UUID id) {

        var persisted = families.findById(id).orElseThrow();

        assertThat(persisted.isRevoked()).isTrue();
        assertThat(persisted.getRevokedAt()).isEqualTo(USED);

        assertThat(persisted.getRevocationReason())
                .isEqualTo(RefreshTokenRevocationReason.LOGOUT);
    }

    @Test
    void shouldRejectDirectSqlConsumptionReversal() {

        var token = createCommittedConsumedToken();

        assertSqlStateProtection(
                """
                UPDATE refresh_tokens
                SET consumed_at = NULL
                WHERE id = ?
                """,
                token.getId(),
                "Refresh token consumption state is immutable"
        );

        assertOriginalConsumption(token.getId());
    }

    @Test
    void shouldRejectDirectSqlConsumptionTimestampChange() {

        var token = createCommittedConsumedToken();

        assertSqlStateProtection(
                """
                UPDATE refresh_tokens
                SET consumed_at = consumed_at + INTERVAL '30 seconds'
                WHERE id = ?
                """,
                token.getId(),
                "Refresh token consumption state is immutable"
        );

        assertOriginalConsumption(token.getId());
    }

    @Test
    void shouldRejectDirectSqlRevocationReversal() {

        var family = createCommittedRevokedFamily();

        assertSqlStateProtection(
                """
                UPDATE refresh_token_families
                SET revoked_at = NULL,
                    revocation_reason = NULL
                WHERE id = ?
                """,
                family.getId(),
                "Refresh token family revocation state is immutable"
        );

        assertOriginalRevocation(family.getId());
    }

    @Test
    void shouldRejectDirectSqlRevocationTimestampChange() {

        var family = createCommittedRevokedFamily();

        assertSqlStateProtection(
                """
                UPDATE refresh_token_families
                SET revoked_at = revoked_at + INTERVAL '30 seconds'
                WHERE id = ?
                """,
                family.getId(),
                "Refresh token family revocation state is immutable"
        );

        assertOriginalRevocation(family.getId());
    }

    @Test
    void shouldRejectDirectSqlRevocationReasonChange() {

        var family = createCommittedRevokedFamily();

        assertSqlStateProtection(
                """
                UPDATE refresh_token_families
                SET revocation_reason = 'TOKEN_REUSE'
                WHERE id = ?
                """,
                family.getId(),
                "Refresh token family revocation state is immutable"
        );

        assertOriginalRevocation(family.getId());
    }

    @Test
    void shouldAllowValidSqlSecurityTransitionsAndNoOpUpdates() {

        UUID userId = createUser();

        var token = java.util.Objects.requireNonNull(
                tx().execute(status ->
                        createToken(createFamily(userId))
                )
        );

        tx().executeWithoutResult(status -> {

            users.findByIdForUpdate(userId).orElseThrow();

            families.findByIdForUpdate(token.getFamilyId())
                    .orElseThrow();

            tokens.findByIdForUpdate(token.getId())
                    .orElseThrow();

            assertThat(jdbc.update(
                    """
                    UPDATE refresh_tokens
                    SET consumed_at = created_at + INTERVAL '60 seconds'
                    WHERE id = ?
                    """,
                    token.getId()
            )).isEqualTo(1);

            assertThat(jdbc.update(
                    """
                    UPDATE refresh_token_families
                    SET revoked_at = created_at + INTERVAL '60 seconds',
                        revocation_reason = 'LOGOUT'
                    WHERE id = ?
                    """,
                    token.getFamilyId()
            )).isEqualTo(1);

            assertThat(jdbc.update(
                    """
                    UPDATE refresh_tokens
                    SET consumed_at = consumed_at
                    WHERE id = ?
                    """,
                    token.getId()
            )).isEqualTo(1);

            assertThat(jdbc.update(
                    """
                    UPDATE refresh_token_families
                    SET revoked_at = revoked_at,
                        revocation_reason = revocation_reason
                    WHERE id = ?
                    """,
                    token.getFamilyId()
            )).isEqualTo(1);
        });

        assertOriginalConsumption(token.getId());
        assertOriginalRevocation(token.getFamilyId());
    }
}

package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.security.*;
import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@Testcontainers
@Transactional
class RefreshTokenPersistenceAdapterTest
        extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_token_adapter_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    private static final Instant START =
            Instant.parse("2026-01-01T10:00:00.123456Z");

    private static final Instant END = START.plusSeconds(3600);
    private static final Instant USED = START.plusSeconds(60);

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    @Autowired
    private UserRepository users;

    @Autowired
    private RefreshTokenFamilyRepository families;

    @Autowired
    private RefreshTokenRepository tokens;

    @PersistenceContext
    private EntityManager em;

    private RefreshTokenFamily family() {
        var user = new User(
                "Refresh Token Test",
                UUID.randomUUID() + "@example.com",
                "test-password-hash",
                UserRole.MANAGER
        );

        user.activate();

        UUID id = users.save(user).getId();

        users.findByIdForUpdate(id).orElseThrow();

        var family = families.save(
                new RefreshTokenFamily(
                        id,
                        START.minusSeconds(86400),
                        START.plusSeconds(86400)
                )
        );

        return families.findByIdForUpdate(family.getId())
                .orElseThrow();
    }

    private RefreshToken token(RefreshTokenFamily family, String hash) {
        return new RefreshToken(family.getId(), hash, START, END);
    }

    private RefreshToken lock(RefreshTokenFamily family, UUID id) {
        users.findByIdForUpdate(family.getUserId()).orElseThrow();
        families.findByIdForUpdate(family.getId()).orElseThrow();
        return tokens.findByIdForUpdate(id).orElseThrow();
    }

    private void assertToken(RefreshToken actual, RefreshToken expected) {
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }

    @Test
    void shouldPersistAndRetrieveToken() {
        var original = token(family(), HASH_A);

        assertToken(tokens.save(original), original);

        em.clear();

        var restored = tokens.findById(original.getId()).orElseThrow();

        assertToken(restored, original);
        assertThat(restored.isConsumed()).isFalse();
        assertThat(restored.isUsable(START.plusSeconds(1))).isTrue();
    }

    @Test
    void shouldPersistConsumedToken() {
        var original = token(family(), HASH_A);

        original.consume(USED);
        tokens.save(original);
        em.clear();

        var restored = tokens.findById(original.getId()).orElseThrow();

        assertToken(restored, original);
        assertThat(restored.isConsumed()).isTrue();
    }

    @Test
    void shouldConsumeExistingToken() {
        var family = family();
        var original = tokens.save(token(family, HASH_A));

        em.clear();

        var locked = lock(family, original.getId());

        locked.consume(USED);
        tokens.save(locked);
        em.clear();

        var restored = tokens.findById(original.getId()).orElseThrow();

        assertToken(restored, locked);
        assertThat(restored.getConsumedAt()).isEqualTo(USED);
        assertThat(restored.isUsable(USED)).isFalse();
    }

    @Test
    void shouldFindTokenByHash() {
        var original = tokens.save(token(family(), HASH_A));

        em.clear();

        assertToken(tokens.findByTokenHash(HASH_A).orElseThrow(), original);
    }

    @Test
    void shouldFindConsumedTokenByHash() {
        var original = token(family(), HASH_A);

        original.consume(USED);
        tokens.save(original);
        em.clear();

        var restored = tokens.findByTokenHash(HASH_A).orElseThrow();

        assertToken(restored, original);
        assertThat(restored.isConsumed()).isTrue();
    }

    @Test
    void shouldFindExpiredTokenByHash() {
        var family = family();

        var original = tokens.save(new RefreshToken(
                family.getId(),
                HASH_A,
                START.minusSeconds(7200),
                START.minusSeconds(3600)
        ));

        em.clear();

        var restored = tokens.findByTokenHash(HASH_A).orElseThrow();

        assertToken(restored, original);
        assertThat(restored.isExpired(START)).isTrue();
        assertThat(restored.isUsable(START)).isFalse();
    }

    @Test
    void shouldReturnEmptyForUnknownIdAndHash() {
        assertThat(tokens.findById(UUID.randomUUID())).isEmpty();
        assertThat(tokens.findByTokenHash(HASH_A)).isEmpty();
    }

    @Test
    void shouldFindTokenForUpdate() {
        var family = family();
        var original = tokens.save(token(family, HASH_A));

        em.clear();

        assertToken(lock(family, original.getId()), original);
    }

    @Test
    void shouldReturnEmptyForUnknownLockedToken() {
        family();

        assertThat(tokens.findByIdForUpdate(UUID.randomUUID())).isEmpty();
    }

    @Test
    void shouldReturnCompleteFamilyTokenHistory() {
        var family = family();
        var previous = token(family, HASH_A);

        previous.consume(USED);
        tokens.save(previous);

        var current = tokens.save(new RefreshToken(
                family.getId(), HASH_B, USED, END
        ));

        em.clear();

        var history = tokens.findByFamilyId(family.getId());

        assertThat(history)
                .extracting(token -> token.getId())
                .containsExactlyInAnyOrder(previous.getId(), current.getId());

        assertThat(history)
                .filteredOn(token -> token.isConsumed())
                .hasSize(1);

        assertThat(history)
                .allMatch(t -> t.getFamilyId().equals(family.getId()));
    }

    @Test
    void shouldIsolateTokensBetweenFamilies() {
        var firstFamily = family();
        var secondFamily = family();

        var first = tokens.save(token(firstFamily, HASH_A));
        var second = tokens.save(token(secondFamily, HASH_B));

        em.clear();

        assertThat(tokens.findByFamilyId(firstFamily.getId()))
                .extracting(token -> token.getId())
                .containsExactly(first.getId());

        assertThat(tokens.findByFamilyId(secondFamily.getId()))
                .extracting(token -> token.getId())
                .containsExactly(second.getId());
    }

    @Test
    void shouldReturnEmptyWhenFamilyHasNoTokens() {
        var family = family();

        em.clear();

        assertThat(tokens.findByFamilyId(family.getId())).isEmpty();
        assertThat(tokens.findUnconsumedByFamilyId(family.getId())).isEmpty();
    }

    @Test
    void shouldReplaceConsumedTokenWithNewToken() {
        var family = family();
        var previous = tokens.save(token(family, HASH_A));

        em.clear();

        var locked = lock(family, previous.getId());

        locked.consume(USED);
        tokens.save(locked);

        assertThat(tokens.findUnconsumedByFamilyId(family.getId())).isEmpty();

        var replacement = tokens.save(new RefreshToken(
                family.getId(), HASH_B, USED, END
        ));

        em.clear();

        assertToken(
                tokens.findUnconsumedByFamilyId(family.getId()).orElseThrow(),
                replacement
        );

        var consumed = tokens.findByTokenHash(HASH_A).orElseThrow();

        assertThat(consumed.isConsumed()).isTrue();
        assertThat(consumed.getConsumedAt()).isEqualTo(USED);
        assertThat(tokens.findByFamilyId(family.getId())).hasSize(2);
    }

    @Test
    void shouldReturnExpiredUnconsumedTokenFromRevokedFamily() {
        var family = family();

        var original = tokens.save(new RefreshToken(
                family.getId(),
                HASH_A,
                START.minusSeconds(7200),
                START.minusSeconds(3600)
        ));

        family.revoke(RefreshTokenRevocationReason.LOGOUT, USED);
        families.save(family);

        em.clear();

        var restored = tokens.findUnconsumedByFamilyId(family.getId())
                .orElseThrow();

        assertToken(restored, original);
        assertThat(restored.isConsumed()).isFalse();
        assertThat(restored.isExpired(START)).isTrue();
        assertThat(restored.isUsable(START)).isFalse();
        assertThat(families.findById(family.getId())
                .orElseThrow().isRevoked()).isTrue();
    }


    private void assertConstraintViolation(
            Runnable operation,
            String constraint
    ) {
        assertThatThrownBy(operation::run)
                .isInstanceOf(
                        org.springframework.dao.DataIntegrityViolationException.class
                )
                .hasStackTraceContaining(constraint);
    }

    @Test
    void shouldRejectDuplicateTokenHash() {
        var firstFamily = family();
        var secondFamily = family();

        tokens.save(token(firstFamily, HASH_A));

        assertConstraintViolation(
                () -> tokens.save(token(secondFamily, HASH_A)),
                "uk_refresh_tokens_token_hash"
        );
    }

    @Test
    void shouldRejectTwoUnconsumedTokensInSameFamily() {
        var family = family();

        tokens.save(token(family, HASH_A));

        assertConstraintViolation(
                () -> tokens.save(token(family, HASH_B)),
                "uk_refresh_tokens_unconsumed_family"
        );
    }

    @Test
    void shouldRejectTokenWithUnknownFamily() {
        var invalid = new RefreshToken(
                UUID.randomUUID(),
                HASH_A,
                START,
                END
        );

        assertConstraintViolation(
                () -> tokens.save(invalid),
                "fk_refresh_tokens_family"
        );
    }

    @Test
    void shouldRejectFamilyWithUnknownUser() {
        var invalid = new RefreshTokenFamily(
                UUID.randomUUID(),
                START,
                END
        );

        assertConstraintViolation(
                () -> families.save(invalid),
                "fk_refresh_token_families_user"
        );
    }

    @Test
    void shouldRejectReplacementOfExpiredUnconsumedToken() {
        var family = family();

        tokens.save(new RefreshToken(
                family.getId(),
                HASH_A,
                START.minusSeconds(7200),
                START.minusSeconds(3600)
        ));

        assertConstraintViolation(
                () -> tokens.save(token(family, HASH_B)),
                "uk_refresh_tokens_unconsumed_family"
        );
    }

    @Test
    void shouldRejectReuseOfConsumedTokenHash() {
        var family = family();

        var original = token(family, HASH_A);

        original.consume(USED);

        tokens.save(original);

        var duplicate = new RefreshToken(
                family.getId(),
                HASH_A,
                USED,
                END
        );

        assertConstraintViolation(
                () -> tokens.save(duplicate),
                "uk_refresh_tokens_token_hash"
        );
    }
}

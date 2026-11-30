package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamily;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenFamilyRepository;
import com.wjlogistics.backend.identity.domain.security.RefreshTokenRevocationReason;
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
class RefreshTokenFamilyPersistenceAdapterTest
        extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_family_adapter_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T10:00:00.123456Z");

    private static final Instant EXPIRES_AT =
            CREATED_AT.plusSeconds(86400);

    private static final Instant REVOKED_AT =
            CREATED_AT.plusSeconds(600);

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenFamilyRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    private UUID createUser() {

        User user = new User(
                "Refresh Token Test",
                UUID.randomUUID() + "@example.com",
                "test-password-hash",
                UserRole.MANAGER
        );

        user.activate();

        UUID id = userRepository.save(user).getId();

        lockUser(id);

        return id;
    }

    private void lockUser(UUID userId) {
        userRepository.findByIdForUpdate(userId)
                .orElseThrow();
    }

    private RefreshTokenFamily createFamily(UUID userId) {
        return new RefreshTokenFamily(
                userId,
                CREATED_AT,
                EXPIRES_AT
        );
    }

    private RefreshTokenFamily persistFamily(UUID userId) {
        return repository.save(createFamily(userId));
    }

    private RefreshTokenFamily persistExpiredFamily(UUID userId) {
        return repository.save(
                new RefreshTokenFamily(
                        userId,
                        CREATED_AT.minusSeconds(86400),
                        CREATED_AT.minusSeconds(60)
                )
        );
    }

    private RefreshTokenFamily persistRevokedFamily(UUID userId) {

        var family = createFamily(userId);

        family.revoke(
                RefreshTokenRevocationReason.LOGOUT,
                REVOKED_AT
        );

        return repository.save(family);
    }

    private void assertFamily(
            RefreshTokenFamily actual,
            RefreshTokenFamily expected
    ) {

        assertThat(actual)
                .usingRecursiveComparison()
                .isEqualTo(expected);
    }

    @Test
    void shouldPersistAndRetrieveFamily() {

        UUID userId = createUser();

        var original = createFamily(userId);

        var saved = repository.save(original);

        assertFamily(saved, original);

        entityManager.clear();

        var restored = repository.findById(original.getId())
                .orElseThrow();

        assertFamily(restored, original);

        assertThat(restored.isActive(CREATED_AT.plusSeconds(1)))
                .isTrue();

        assertThat(restored.getRevokedAt()).isNull();

        assertThat(restored.getRevocationReason()).isNull();
    }

    @Test
    void shouldPersistRevokedFamily() {

        UUID userId = createUser();

        var original = persistRevokedFamily(userId);

        entityManager.clear();

        var restored = repository.findById(original.getId())
                .orElseThrow();

        assertFamily(restored, original);

        assertThat(restored.isRevoked()).isTrue();

        assertThat(restored.getRevokedAt())
                .isEqualTo(REVOKED_AT);

        assertThat(restored.getRevocationReason())
                .isEqualTo(RefreshTokenRevocationReason.LOGOUT);
    }

    @Test
    void shouldRevokeExistingFamily() {

        UUID userId = createUser();

        var original = persistFamily(userId);

        entityManager.clear();

        lockUser(userId);

        var family = repository.findByIdForUpdate(original.getId())
                .orElseThrow();

        family.revoke(
                RefreshTokenRevocationReason.TOKEN_REUSE,
                REVOKED_AT
        );

        repository.save(family);

        entityManager.clear();

        var restored = repository.findById(original.getId())
                .orElseThrow();

        assertThat(restored.isRevoked()).isTrue();

        assertThat(restored.isActive(REVOKED_AT)).isFalse();

        assertThat(restored.getRevokedAt())
                .isEqualTo(REVOKED_AT);

        assertThat(restored.getRevocationReason())
                .isEqualTo(RefreshTokenRevocationReason.TOKEN_REUSE);

        assertThat(restored.getUserId()).isEqualTo(userId);

        assertThat(restored.getCreatedAt()).isEqualTo(CREATED_AT);

        assertThat(restored.getExpiresAt()).isEqualTo(EXPIRES_AT);
    }

    @Test
    void shouldPreserveOriginalRevocation() {

        UUID userId = createUser();

        var original = persistRevokedFamily(userId);

        entityManager.clear();

        lockUser(userId);

        var family = repository.findByIdForUpdate(original.getId())
                .orElseThrow();

        family.revoke(
                RefreshTokenRevocationReason.SECURITY_EVENT,
                REVOKED_AT.plusSeconds(60)
        );

        repository.save(family);

        entityManager.clear();

        var restored = repository.findById(original.getId())
                .orElseThrow();

        assertFamily(restored, original);

        assertThat(restored.getRevokedAt())
                .isEqualTo(REVOKED_AT);

        assertThat(restored.getRevocationReason())
                .isEqualTo(RefreshTokenRevocationReason.LOGOUT);
    }

    @Test
    void shouldReturnEmptyForUnknownId() {

        assertThat(repository.findById(UUID.randomUUID()))
                .isEmpty();
    }

    @Test
    void shouldReturnCompleteUserFamilyHistory() {

        UUID userId = createUser();

        var active = persistFamily(userId);

        var expired = persistExpiredFamily(userId);

        var revoked = persistRevokedFamily(userId);

        entityManager.clear();

        var result = repository.findByUserId(userId);

        assertThat(result)
                .extracting(RefreshTokenFamily::getId)
                .containsExactlyInAnyOrder(
                        active.getId(),
                        expired.getId(),
                        revoked.getId()
                );

        assertThat(result)
                .allMatch(family -> family.getUserId().equals(userId));
    }

    @Test
    void shouldIsolateFamiliesBetweenUsers() {

        UUID firstUser = createUser();

        UUID secondUser = createUser();

        var firstFamily = persistFamily(firstUser);

        var secondFamily = persistFamily(secondUser);

        entityManager.clear();

        assertThat(repository.findByUserId(firstUser))
                .extracting(RefreshTokenFamily::getId)
                .containsExactly(firstFamily.getId());

        assertThat(repository.findByUserId(secondUser))
                .extracting(RefreshTokenFamily::getId)
                .containsExactly(secondFamily.getId());
    }

    @Test
    void shouldFindFamilyForUpdate() {

        UUID userId = createUser();

        var original = persistFamily(userId);

        entityManager.clear();

        lockUser(userId);

        var restored = repository.findByIdForUpdate(original.getId())
                .orElseThrow();

        assertFamily(restored, original);
    }

    @Test
    void shouldFindUnrevokedFamiliesIncludingExpiredOnes() {

        UUID userId = createUser();

        var active = persistFamily(userId);

        var expired = persistExpiredFamily(userId);

        persistRevokedFamily(userId);

        UUID otherUser = createUser();

        persistFamily(otherUser);

        entityManager.clear();

        lockUser(userId);

        var result = repository
                .findUnrevokedByUserIdForUpdate(userId);

        assertThat(result)
                .extracting(RefreshTokenFamily::getId)
                .containsExactlyInAnyOrder(
                        active.getId(),
                        expired.getId()
                );

        assertThat(result)
                .noneMatch(RefreshTokenFamily::isRevoked);

        assertThat(result)
                .anyMatch(family -> family.isExpired(CREATED_AT));
    }

    @Test
    void shouldLockUnrevokedFamiliesInDeterministicIdOrder() {

        UUID userId = createUser();

        UUID firstId = UUID.fromString(
                "00000000-0000-0000-0000-000000000001"
        );

        UUID secondId = UUID.fromString(
                "80000000-0000-0000-0000-000000000002"
        );

        repository.save(
                RefreshTokenFamily.restore(
                        secondId,
                        userId,
                        CREATED_AT,
                        EXPIRES_AT,
                        null,
                        null
                )
        );

        repository.save(
                RefreshTokenFamily.restore(
                        firstId,
                        userId,
                        CREATED_AT,
                        EXPIRES_AT,
                        null,
                        null
                )
        );

        entityManager.clear();

        lockUser(userId);

        assertThat(repository.findUnrevokedByUserIdForUpdate(userId))
                .extracting(RefreshTokenFamily::getId)
                .containsExactly(firstId, secondId);
    }

    @Test
    void shouldReturnEmptyWhenUserHasNoFamilies() {

        UUID userId = createUser();

        entityManager.clear();

        assertThat(repository.findByUserId(userId))
                .isEmpty();

        lockUser(userId);

        assertThat(repository.findUnrevokedByUserIdForUpdate(userId))
                .isEmpty();
    }

    @Test
    void shouldReturnEmptyWhenLockedFamilyDoesNotExist() {

        UUID userId = createUser();

        lockUser(userId);

        assertThat(repository.findByIdForUpdate(UUID.randomUUID()))
                .isEmpty();
    }
}

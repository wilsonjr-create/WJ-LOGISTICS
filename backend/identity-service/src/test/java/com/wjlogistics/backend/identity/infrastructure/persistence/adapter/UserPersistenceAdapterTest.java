package com.wjlogistics.backend.identity.infrastructure.persistence.adapter;

import com.wjlogistics.backend.shared.security.jwt.RsaIntegrationTestSupport;

import com.wjlogistics.backend.identity.application.exception.DuplicateEmailException;
import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRepository;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.UserStatus;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Testcontainers
@Transactional
class UserPersistenceAdapterTest extends RsaIntegrationTestSupport {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17-alpine");

    static {
        postgres.withDatabaseName("wjlogistics_user_adapter_test");
        postgres.withUsername("test_user");
        postgres.withPassword("test_password");
    }

    @Autowired
    private UserRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    private User createUser(String email, UserRole role) {

        return new User(
                "John Smith",
                email,
                "test-password-hash",
                role
        );
    }

    @Test
    void shouldPersistAndRetrieveUser() {

        User original = createUser(
                "john@example.com",
                UserRole.MANAGER
        );

        repository.save(original);

        entityManager.clear();

        User restored = repository.findById(original.getId())
                .orElseThrow();

        assertAll(
                () -> assertEquals(original.getId(), restored.getId()),
                () -> assertEquals(original.getFullName(), restored.getFullName()),
                () -> assertEquals(original.getEmail(), restored.getEmail()),
                () -> assertEquals(original.getPasswordHash(), restored.getPasswordHash()),
                () -> assertEquals(original.getRole(), restored.getRole()),
                () -> assertEquals(original.getStatus(), restored.getStatus()),
                () -> assertNotNull(restored.getCreatedAt()),
                () -> assertNotNull(restored.getUpdatedAt()),
                () -> assertNull(restored.getLastLoginAt())
        );
    }

    @Test
    void shouldUpdateExistingUser() {

        User user = repository.save(
                createUser("john@example.com", UserRole.MANAGER)
        );

        entityManager.clear();

        user = repository.findByIdForUpdate(user.getId())
                .orElseThrow();

        user.activate();
        user.changeFullName("John Updated");
        user.changeRole(UserRole.ADMIN);
        user.changePasswordHash("updated-test-hash");
        user.recordLogin();

        repository.save(user);

        entityManager.clear();

        User restored = repository.findById(user.getId())
                .orElseThrow();

        assertAll(
                () -> assertEquals("John Updated", restored.getFullName()),
                () -> assertEquals(UserRole.ADMIN, restored.getRole()),
                () -> assertEquals(UserStatus.ACTIVE, restored.getStatus()),
                () -> assertEquals("updated-test-hash", restored.getPasswordHash()),
                () -> assertNotNull(restored.getLastLoginAt()),
                () -> assertEquals(1L, repository.count())
        );
    }

    @Test
    void shouldFindUserByNormalizedEmail() {

        User user = repository.save(
                createUser("john@example.com", UserRole.VIEWER)
        );

        entityManager.clear();

        User found = repository.findByEmail(
                "  JOHN@EXAMPLE.COM  "
        ).orElseThrow();

        assertEquals(user.getId(), found.getId());
    }

    @Test
    void shouldDetectExistingEmail() {

        repository.save(
                createUser("john@example.com", UserRole.VIEWER)
        );

        assertTrue(repository.existsByEmail(
                " JOHN@EXAMPLE.COM "
        ));
    }

    @Test
    void shouldReturnFalseForUnknownEmail() {

        assertFalse(repository.existsByEmail(
                "unknown@example.com"
        ));
    }

    @Test
    void shouldReturnEmptyForUnknownEmail() {

        assertTrue(repository.findByEmail(
                "unknown@example.com"
        ).isEmpty());
    }

    @Test
    void shouldReturnEmptyForUnknownId() {

        assertTrue(repository.findById(
                UUID.randomUUID()
        ).isEmpty());
    }

    @Test
    void shouldFindAllUsers() {

        repository.save(
                createUser("john@example.com", UserRole.ADMIN)
        );

        repository.save(
                createUser("jane@example.com", UserRole.VIEWER)
        );

        entityManager.clear();

        assertEquals(2, repository.findAll().size());
    }

    @Test
    void shouldFilterUsersByRole() {

        User admin = repository.save(
                createUser("admin@example.com", UserRole.ADMIN)
        );

        repository.save(
                createUser("driver@example.com", UserRole.DRIVER)
        );

        entityManager.clear();

        var users = repository.findByRole(UserRole.ADMIN);

        assertEquals(1, users.size());
        assertEquals(admin.getId(), users.getFirst().getId());
    }

    @Test
    void shouldFilterUsersByStatus() {

        User active = createUser(
                "active@example.com", UserRole.MANAGER
        );

        active.activate();

        repository.save(active);

        repository.save(
                createUser("pending@example.com", UserRole.VIEWER)
        );

        entityManager.clear();

        var users = repository.findByStatus(UserStatus.ACTIVE);

        assertEquals(1, users.size());
        assertEquals(active.getId(), users.getFirst().getId());
    }

    @Test
    void shouldCountPersistedUsers() {

        assertEquals(0L, repository.count());

        repository.save(
                createUser("first@example.com", UserRole.DRIVER)
        );

        repository.save(
                createUser("second@example.com", UserRole.MANAGER)
        );

        assertEquals(2L, repository.count());
    }

    @Test
    void shouldTranslateDuplicateEmailViolation() {

        repository.save(
                createUser("duplicate@example.com", UserRole.VIEWER)
        );

        entityManager.clear();

        assertThrows(
                DuplicateEmailException.class,
                () -> repository.save(
                        createUser(
                                "DUPLICATE@EXAMPLE.COM",
                                UserRole.MANAGER
                        )
                )
        );
    }

    @Test
    void shouldRejectNullEmailLookup() {

        var exception = assertThrows(
                InvalidDataAccessApiUsageException.class,
                () -> repository.findByEmail(null)
        );

        assertInstanceOf(
                IllegalArgumentException.class,
                exception.getCause()
        );
    }

    @Test
    void shouldRejectBlankEmailLookup() {

        var exception = assertThrows(
                InvalidDataAccessApiUsageException.class,
                () -> repository.existsByEmail("   ")
        );

        assertInstanceOf(
                IllegalArgumentException.class,
                exception.getCause()
        );
    }
}

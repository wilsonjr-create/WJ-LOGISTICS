package com.wjlogistics.backend.identity.infrastructure.persistence.mapper;

import com.wjlogistics.backend.identity.domain.User;
import com.wjlogistics.backend.identity.domain.UserRole;
import com.wjlogistics.backend.identity.domain.UserStatus;
import com.wjlogistics.backend.identity.infrastructure.persistence.entity.UserJpaEntity;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UserMapperTest {

    private static final UUID ID =
            UUID.fromString("12345678-1234-1234-1234-123456789012");

    private static final Instant CREATED =
            Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant UPDATED =
            Instant.parse("2026-01-02T10:00:00Z");

    private static final Instant LAST_LOGIN =
            Instant.parse("2026-01-02T09:00:00Z");

    private User createUser(UserRole role, UserStatus status) {

        return User.restore(
                ID,
                "John Smith",
                "john@example.com",
                "test-password-hash",
                role,
                status,
                CREATED,
                UPDATED,
                LAST_LOGIN
        );
    }

    @Test
    void shouldMapAllDomainFieldsToEntity() {

        User user = createUser(
                UserRole.MANAGER,
                UserStatus.ACTIVE
        );

        UserJpaEntity entity = UserMapper.toEntity(user);

        assertAll(
                () -> assertEquals(ID, entity.getId()),
                () -> assertEquals("John Smith", entity.getFullName()),
                () -> assertEquals("john@example.com", entity.getEmail()),
                () -> assertEquals("test-password-hash", entity.getPasswordHash()),
                () -> assertEquals(UserRole.MANAGER, entity.getRole()),
                () -> assertEquals(UserStatus.ACTIVE, entity.getStatus()),
                () -> assertEquals(CREATED, entity.getCreatedAt()),
                () -> assertEquals(UPDATED, entity.getUpdatedAt()),
                () -> assertEquals(LAST_LOGIN, entity.getLastLoginAt())
        );
    }

    @Test
    void shouldMapAllEntityFieldsToDomain() {

        UserJpaEntity entity = new UserJpaEntity(
                ID,
                "John Smith",
                "john@example.com",
                "test-password-hash",
                UserRole.ADMIN,
                UserStatus.SUSPENDED,
                CREATED,
                UPDATED,
                LAST_LOGIN
        );

        User user = UserMapper.toDomain(entity);

        assertAll(
                () -> assertEquals(ID, user.getId()),
                () -> assertEquals("John Smith", user.getFullName()),
                () -> assertEquals("john@example.com", user.getEmail()),
                () -> assertEquals("test-password-hash", user.getPasswordHash()),
                () -> assertEquals(UserRole.ADMIN, user.getRole()),
                () -> assertEquals(UserStatus.SUSPENDED, user.getStatus()),
                () -> assertEquals(CREATED, user.getCreatedAt()),
                () -> assertEquals(UPDATED, user.getUpdatedAt()),
                () -> assertEquals(LAST_LOGIN, user.getLastLoginAt()),
                () -> assertFalse(user.canAuthenticate())
        );
    }

    @ParameterizedTest
    @EnumSource(UserRole.class)
    void shouldPreserveEveryUserRole(UserRole role) {

        User original = createUser(role, UserStatus.ACTIVE);

        User restored = UserMapper.toDomain(
                UserMapper.toEntity(original)
        );

        assertEquals(role, restored.getRole());
        assertEquals(ID, restored.getId());
    }

    @ParameterizedTest
    @EnumSource(UserStatus.class)
    void shouldPreserveEveryUserStatus(UserStatus status) {

        User original = createUser(UserRole.MANAGER, status);

        User restored = UserMapper.toDomain(
                UserMapper.toEntity(original)
        );

        assertEquals(status, restored.getStatus());

        assertEquals(
                status == UserStatus.ACTIVE,
                restored.canAuthenticate()
        );
    }

    @Test
    void shouldPreserveNullLastLogin() {

        User original = new User(
                "Jane Smith",
                "jane@example.com",
                "test-hash",
                UserRole.VIEWER
        );

        UserJpaEntity entity = UserMapper.toEntity(original);

        User restored = UserMapper.toDomain(entity);

        assertNull(entity.getLastLoginAt());
        assertNull(restored.getLastLoginAt());
        assertEquals(original.getId(), restored.getId());
        assertEquals(
                UserStatus.PENDING_VERIFICATION,
                restored.getStatus()
        );
    }

    @Test
    void shouldRejectNullDomainUser() {

        assertThrows(
                NullPointerException.class,
                () -> UserMapper.toEntity(null)
        );
    }

    @Test
    void shouldRejectNullJpaEntity() {

        assertThrows(
                NullPointerException.class,
                () -> UserMapper.toDomain(null)
        );
    }
}

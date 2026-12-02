package com.wjlogistics.backend.identity.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UserRestorationTest {

    private static final UUID ID = UUID.randomUUID();

    private static final Instant CREATED_AT =
            Instant.parse("2026-01-01T10:00:00Z");

    private static final Instant UPDATED_AT =
            Instant.parse("2026-01-02T10:00:00Z");

    private static final Instant LAST_LOGIN_AT =
            Instant.parse("2026-01-02T09:00:00Z");

    private static final String HASH = "test-password-hash";

    private User restoreUser(
            UUID id,
            UserRole role,
            UserStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant lastLoginAt
    ) {
        return User.restore(
                id,
                "John Smith",
                "john@wjlogistics.com",
                HASH,
                role,
                status,
                createdAt,
                updatedAt,
                lastLoginAt
        );
    }

    @Test
    void shouldRestoreAllUserProperties() {

        User user = restoreUser(
                ID, UserRole.MANAGER, UserStatus.ACTIVE,
                CREATED_AT, UPDATED_AT, LAST_LOGIN_AT
        );

        assertEquals(ID, user.getId());
        assertEquals("John Smith", user.getFullName());
        assertEquals("john@wjlogistics.com", user.getEmail());
        assertEquals(HASH, user.getPasswordHash());
        assertEquals(UserRole.MANAGER, user.getRole());
        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertEquals(CREATED_AT, user.getCreatedAt());
        assertEquals(UPDATED_AT, user.getUpdatedAt());
        assertEquals(LAST_LOGIN_AT, user.getLastLoginAt());
        assertTrue(user.canAuthenticate());
    }

    @Test
    void shouldRestoreUserWithoutPreviousLogin() {

        User user = restoreUser(
                ID, UserRole.VIEWER, UserStatus.PENDING_VERIFICATION,
                CREATED_AT, UPDATED_AT, null
        );

        assertNull(user.getLastLoginAt());
        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldRejectNullId() {

        assertThrows(NullPointerException.class, () ->
                restoreUser(null, UserRole.ADMIN, UserStatus.ACTIVE,
                        CREATED_AT, UPDATED_AT, null));
    }

    @Test
    void shouldRejectNullRole() {

        assertThrows(NullPointerException.class, () ->
                restoreUser(ID, null, UserStatus.ACTIVE,
                        CREATED_AT, UPDATED_AT, null));
    }

    @Test
    void shouldRejectNullStatus() {

        assertThrows(NullPointerException.class, () ->
                restoreUser(ID, UserRole.ADMIN, null,
                        CREATED_AT, UPDATED_AT, null));
    }

    @Test
    void shouldRejectNullCreationTimestamp() {

        assertThrows(NullPointerException.class, () ->
                restoreUser(ID, UserRole.ADMIN, UserStatus.ACTIVE,
                        null, UPDATED_AT, null));
    }

    @Test
    void shouldRejectNullUpdateTimestamp() {

        assertThrows(NullPointerException.class, () ->
                restoreUser(ID, UserRole.ADMIN, UserStatus.ACTIVE,
                        CREATED_AT, null, null));
    }

    @Test
    void shouldRejectUpdateBeforeCreation() {

        assertThrows(IllegalArgumentException.class, () ->
                restoreUser(ID, UserRole.ADMIN, UserStatus.ACTIVE,
                        CREATED_AT, CREATED_AT.minusSeconds(1), null));
    }

    @Test
    void shouldRejectLoginBeforeCreation() {

        assertThrows(IllegalArgumentException.class, () ->
                restoreUser(ID, UserRole.ADMIN, UserStatus.ACTIVE,
                        CREATED_AT, UPDATED_AT,
                        CREATED_AT.minusSeconds(1)));
    }

    @Test
    void shouldRejectLoginAfterLastUpdate() {

        assertThrows(IllegalArgumentException.class, () ->
                restoreUser(ID, UserRole.ADMIN, UserStatus.ACTIVE,
                        CREATED_AT, UPDATED_AT,
                        UPDATED_AT.plusSeconds(1)));
    }

    @Test
    void shouldAcceptEqualTimestamps() {

        User user = restoreUser(
                ID, UserRole.ADMIN, UserStatus.ACTIVE,
                CREATED_AT, CREATED_AT, CREATED_AT
        );

        assertEquals(CREATED_AT, user.getUpdatedAt());
        assertEquals(CREATED_AT, user.getLastLoginAt());
    }

    @Test
    void shouldPreserveBusinessRulesAfterRestoration() {

        User user = restoreUser(
                ID, UserRole.DRIVER, UserStatus.SUSPENDED,
                CREATED_AT, UPDATED_AT, LAST_LOGIN_AT
        );

        assertFalse(user.canAuthenticate());
        assertThrows(IllegalStateException.class, user::recordLogin);

        user.restoreAccess();

        assertTrue(user.canAuthenticate());

        user.recordLogin();

        assertEquals(ID, user.getId());
        assertEquals(CREATED_AT, user.getCreatedAt());
        assertEquals(UserRole.DRIVER, user.getRole());
        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertEquals(user.getLastLoginAt(), user.getUpdatedAt());
    }
}

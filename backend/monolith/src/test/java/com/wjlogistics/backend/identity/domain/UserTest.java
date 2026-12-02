package com.wjlogistics.backend.identity.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    private static final String TEST_HASH = "test-password-hash";

    private User createUser() {
        return new User(
                "John Smith",
                "john@wjlogistics.com",
                TEST_HASH,
                UserRole.MANAGER
        );
    }

    @Test
    void shouldCreateUserSuccessfully() {

        User user = createUser();

        assertNotNull(user.getId());
        assertEquals("John Smith", user.getFullName());
        assertEquals("john@wjlogistics.com", user.getEmail());
        assertEquals(TEST_HASH, user.getPasswordHash());
        assertEquals(UserRole.MANAGER, user.getRole());
        assertEquals(UserStatus.PENDING_VERIFICATION, user.getStatus());
        assertNotNull(user.getCreatedAt());
        assertEquals(user.getCreatedAt(), user.getUpdatedAt());
        assertNull(user.getLastLoginAt());
        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldNormalizeEmail() {

        User user = new User(
                "John Smith",
                "  JOHN@WJLOGISTICS.COM  ",
                TEST_HASH,
                UserRole.VIEWER
        );

        assertEquals("john@wjlogistics.com", user.getEmail());
    }

    @Test
    void shouldRejectEmptyFullName() {

        assertThrows(IllegalArgumentException.class, () ->
                new User("", "john@example.com",
                        TEST_HASH, UserRole.VIEWER));
    }

    @Test
    void shouldRejectNullEmail() {

        assertThrows(IllegalArgumentException.class, () ->
                new User("John Smith", null,
                        TEST_HASH, UserRole.VIEWER));
    }

    @Test
    void shouldRejectInvalidEmail() {

        assertThrows(IllegalArgumentException.class, () ->
                new User("John Smith", "invalid-email",
                        TEST_HASH, UserRole.VIEWER));
    }

    @Test
    void shouldRejectEmptyPasswordHash() {

        assertThrows(IllegalArgumentException.class, () ->
                new User("John Smith", "john@example.com",
                        "", UserRole.VIEWER));
    }

    @Test
    void shouldRejectNullRole() {

        assertThrows(NullPointerException.class, () ->
                new User("John Smith", "john@example.com",
                        TEST_HASH, null));
    }

    @Test
    void shouldActivatePendingUser() {

        User user = createUser();

        user.activate();

        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertTrue(user.canAuthenticate());
    }

    @Test
    void shouldRejectActivationOfActiveUser() {

        User user = createUser();
        user.activate();

        assertThrows(IllegalStateException.class, user::activate);
    }

    @Test
    void shouldSuspendActiveUser() {

        User user = createUser();
        user.activate();

        user.suspend();

        assertEquals(UserStatus.SUSPENDED, user.getStatus());
        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldRejectSuspensionOfPendingUser() {

        User user = createUser();

        assertThrows(IllegalStateException.class, user::suspend);
    }

    @Test
    void shouldRestoreSuspendedUser() {

        User user = createUser();
        user.activate();
        user.suspend();

        user.restoreAccess();

        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertTrue(user.canAuthenticate());
    }

    @Test
    void shouldRejectRestorationOfNonSuspendedUser() {

        User user = createUser();

        assertThrows(IllegalStateException.class, user::restoreAccess);
    }

    @Test
    void shouldDeactivateUser() {

        User user = createUser();
        user.activate();

        user.deactivate();

        assertEquals(UserStatus.INACTIVE, user.getStatus());
        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldReactivateInactiveUser() {

        User user = createUser();
        user.activate();
        user.deactivate();

        user.activate();

        assertEquals(UserStatus.ACTIVE, user.getStatus());
        assertTrue(user.canAuthenticate());
    }

    @Test
    void shouldChangeFullName() {

        User user = createUser();

        user.changeFullName("  John Michael Smith  ");

        assertEquals("John Michael Smith", user.getFullName());
        assertFalse(user.getUpdatedAt().isBefore(user.getCreatedAt()));
    }

    @Test
    void shouldChangePasswordHash() {

        User user = createUser();

        user.changePasswordHash("new-test-password-hash");

        assertEquals("new-test-password-hash", user.getPasswordHash());
    }

    @Test
    void shouldChangeUserRole() {

        User user = createUser();

        user.changeRole(UserRole.ADMIN);

        assertEquals(UserRole.ADMIN, user.getRole());
    }

    @Test
    void shouldRecordSuccessfulLogin() {

        User user = createUser();
        user.activate();

        user.recordLogin();

        assertNotNull(user.getLastLoginAt());
        assertEquals(user.getLastLoginAt(), user.getUpdatedAt());
        assertFalse(user.getLastLoginAt().isBefore(user.getCreatedAt()));
    }

    @Test
    void shouldRejectLoginOfInactiveUser() {

        User user = createUser();
        user.activate();
        user.deactivate();

        assertThrows(IllegalStateException.class, user::recordLogin);
        assertNull(user.getLastLoginAt());
    }
}

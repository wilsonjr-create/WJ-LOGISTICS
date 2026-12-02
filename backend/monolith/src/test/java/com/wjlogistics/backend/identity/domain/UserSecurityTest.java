package com.wjlogistics.backend.identity.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UserSecurityTest {

    private User createUser() {
        return new User(
                "John Smith",
                "john@example.com",
                "test-password-hash",
                UserRole.MANAGER
        );
    }

    @Test
    void shouldRejectFullNameAboveMaximumLength() {

        assertThrows(IllegalArgumentException.class, () ->
                new User(
                        "A".repeat(151),
                        "john@example.com",
                        "test-hash",
                        UserRole.MANAGER
                )
        );
    }

    @Test
    void shouldAcceptMaximumFullNameLength() {

        User user = new User(
                "A".repeat(150),
                "john@example.com",
                "test-hash",
                UserRole.MANAGER
        );

        assertEquals(150, user.getFullName().length());
    }

    @Test
    void shouldRejectPasswordHashAboveMaximumLength() {

        assertThrows(IllegalArgumentException.class, () ->
                new User(
                        "John Smith",
                        "john@example.com",
                        "A".repeat(256),
                        UserRole.MANAGER
                )
        );
    }

    @Test
    void shouldAcceptMaximumPasswordHashLength() {

        User user = new User(
                "John Smith",
                "john@example.com",
                "A".repeat(255),
                UserRole.MANAGER
        );

        assertEquals(255, user.getPasswordHash().length());
    }

    @Test
    void shouldRejectInvalidFullNameUpdate() {

        User user = createUser();

        assertThrows(IllegalArgumentException.class,
                () -> user.changeFullName("A".repeat(151)));

        assertEquals("John Smith", user.getFullName());
    }

    @Test
    void shouldRejectInvalidPasswordHashUpdate() {

        User user = createUser();

        String originalHash = user.getPasswordHash();

        assertThrows(IllegalArgumentException.class,
                () -> user.changePasswordHash("A".repeat(256)));

        assertEquals(originalHash, user.getPasswordHash());
    }

    @Test
    void shouldRejectDeactivationOfSuspendedUser() {

        User user = createUser();

        user.activate();
        user.suspend();

        assertThrows(IllegalStateException.class,
                user::deactivate);

        assertEquals(UserStatus.SUSPENDED, user.getStatus());
        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldRejectDeactivationOfPendingUser() {

        User user = createUser();

        assertThrows(IllegalStateException.class,
                user::deactivate);

        assertEquals(
                UserStatus.PENDING_VERIFICATION,
                user.getStatus()
        );

        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldRejectRepeatedDeactivation() {

        User user = createUser();

        user.activate();
        user.deactivate();

        assertThrows(IllegalStateException.class,
                user::deactivate);

        assertEquals(UserStatus.INACTIVE, user.getStatus());
    }

    @Test
    void shouldRejectDirectActivationOfSuspendedUser() {

        User user = createUser();

        user.activate();
        user.suspend();

        assertThrows(IllegalStateException.class,
                user::activate);

        assertEquals(UserStatus.SUSPENDED, user.getStatus());
        assertFalse(user.canAuthenticate());
    }

    @Test
    void shouldRejectLoginOfSuspendedUser() {

        User user = createUser();

        user.activate();
        user.suspend();

        assertThrows(IllegalStateException.class,
                user::recordLogin);

        assertNull(user.getLastLoginAt());
    }

    @Test
    void shouldRejectLoginOfPendingUser() {

        User user = createUser();

        assertThrows(IllegalStateException.class,
                user::recordLogin);

        assertNull(user.getLastLoginAt());
    }

    @Test
    void shouldRejectRestorationWithOversizedFullName() {

        Instant now = Instant.now();

        assertThrows(IllegalArgumentException.class, () ->
                User.restore(
                        UUID.randomUUID(),
                        "A".repeat(151),
                        "john@example.com",
                        "test-hash",
                        UserRole.MANAGER,
                        UserStatus.ACTIVE,
                        now,
                        now,
                        null
                )
        );
    }

    @Test
    void shouldRejectRestorationWithOversizedPasswordHash() {

        Instant now = Instant.now();

        assertThrows(IllegalArgumentException.class, () ->
                User.restore(
                        UUID.randomUUID(),
                        "John Smith",
                        "john@example.com",
                        "A".repeat(256),
                        UserRole.MANAGER,
                        UserStatus.ACTIVE,
                        now,
                        now,
                        null
                )
        );
    }
}

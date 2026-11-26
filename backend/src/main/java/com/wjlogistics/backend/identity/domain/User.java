package com.wjlogistics.backend.identity.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public class User {

    private final UUID id;
    private final String email;
    private final Instant createdAt;

    private String fullName;
    private String passwordHash;
    private UserRole role;
    private UserStatus status;
    private Instant updatedAt;
    private Instant lastLoginAt;

    public User(
            String fullName,
            String email,
            String passwordHash,
            UserRole role
    ) {
        this.id = UUID.randomUUID();
        this.fullName = requireFullName(fullName);
        this.email = normalizeEmail(email);
        this.passwordHash = requirePasswordHash(passwordHash);
        this.role = Objects.requireNonNull(role, "Role is required");
        this.status = UserStatus.PENDING_VERIFICATION;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    private static String requireText(String value, String field) {

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }

        return value.trim();
    }

    private static String requireFullName(String fullName) {

        String normalized = requireText(fullName, "Full name");

        if (normalized.codePointCount(0, normalized.length()) > 150) {
            throw new IllegalArgumentException(
                    "Full name cannot exceed 150 characters");
        }

        return normalized;
    }

    private static String normalizeEmail(String email) {

        String normalized = requireText(email, "Email")
                .toLowerCase(Locale.ROOT);

        if (normalized.length() > 254 ||
                !normalized.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Invalid email address");
        }

        return normalized;
    }

    private static String requirePasswordHash(String hash) {

        if (hash == null || hash.isBlank()) {
            throw new IllegalArgumentException("Password hash is required");
        }

        if (hash.codePointCount(0, hash.length()) > 255) {
            throw new IllegalArgumentException(
                    "Password hash cannot exceed 255 characters");
        }

        return hash;
    }

    public void activate() {

        if (status != UserStatus.PENDING_VERIFICATION &&
                status != UserStatus.INACTIVE) {
            throw new IllegalStateException(
                    "User cannot be activated from status: " + status);
        }

        this.status = UserStatus.ACTIVE;
        touch();
    }

    public void suspend() {

        requireActive();

        this.status = UserStatus.SUSPENDED;
        touch();
    }

    public void restoreAccess() {

        if (status != UserStatus.SUSPENDED) {
            throw new IllegalStateException("User is not suspended");
        }

        this.status = UserStatus.ACTIVE;
        touch();
    }

    public void deactivate() {

        if (status != UserStatus.ACTIVE) {
            throw new IllegalStateException(
                    "User cannot be deactivated from status: " + status);
        }

        this.status = UserStatus.INACTIVE;
        touch();
    }

    public void changeFullName(String fullName) {

        this.fullName = requireFullName(fullName);
        touch();
    }

    public void changePasswordHash(String passwordHash) {

        this.passwordHash = requirePasswordHash(passwordHash);
        touch();
    }

    public void changeRole(UserRole role) {

        this.role = Objects.requireNonNull(role, "Role is required");
        touch();
    }

    public void recordLogin() {

        requireActive();

        this.lastLoginAt = Instant.now();
        this.updatedAt = this.lastLoginAt;
    }

    public boolean canAuthenticate() {
        return status == UserStatus.ACTIVE;
    }

    private void requireActive() {

        if (!canAuthenticate()) {
            throw new IllegalStateException("User account is not active");
        }
    }

    private void touch() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public UserRole getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    private User(
            UUID id,
            String fullName,
            String email,
            String passwordHash,
            UserRole role,
            UserStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant lastLoginAt
    ) {
        this.id = Objects.requireNonNull(id, "User ID is required");
        this.fullName = requireFullName(fullName);
        this.email = normalizeEmail(email);
        this.passwordHash = requirePasswordHash(passwordHash);
        this.role = Objects.requireNonNull(role, "Role is required");
        this.status = Objects.requireNonNull(status, "Status is required");

        this.createdAt = Objects.requireNonNull(
                createdAt, "Creation timestamp is required");

        this.updatedAt = Objects.requireNonNull(
                updatedAt, "Update timestamp is required");

        if (updatedAt.isBefore(createdAt)) {
            throw new IllegalArgumentException(
                    "Update timestamp cannot precede creation timestamp");
        }

        if (lastLoginAt != null &&
                (lastLoginAt.isBefore(createdAt) ||
                 lastLoginAt.isAfter(updatedAt))) {
            throw new IllegalArgumentException(
                    "Invalid last login timestamp");
        }

        this.lastLoginAt = lastLoginAt;
    }

    public static User restore(
            UUID id,
            String fullName,
            String email,
            String passwordHash,
            UserRole role,
            UserStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant lastLoginAt
    ) {
        return new User(
                id,
                fullName,
                email,
                passwordHash,
                role,
                status,
                createdAt,
                updatedAt,
                lastLoginAt
        );
    }
}



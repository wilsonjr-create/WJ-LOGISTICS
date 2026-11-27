package com.wjlogistics.backend.identity.domain.security;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class RefreshTokenFamily {

    private final UUID id;

    private final UUID userId;

    private final Instant createdAt;

    private final Instant expiresAt;

    private Instant revokedAt;

    private RefreshTokenRevocationReason revocationReason;

    public RefreshTokenFamily(
            UUID userId,
            Instant createdAt,
            Instant expiresAt
    ) {

        this(
                UUID.randomUUID(),
                userId,
                createdAt,
                expiresAt,
                null,
                null
        );
    }

    private RefreshTokenFamily(
            UUID id,
            UUID userId,
            Instant createdAt,
            Instant expiresAt,
            Instant revokedAt,
            RefreshTokenRevocationReason revocationReason
    ) {

        this.id = Objects.requireNonNull(
                id,
                "Family ID is required"
        );

        this.userId = Objects.requireNonNull(
                userId,
                "User ID is required"
        );

        this.createdAt = Objects.requireNonNull(
                createdAt,
                "Creation timestamp is required"
        );

        this.expiresAt = Objects.requireNonNull(
                expiresAt,
                "Expiration timestamp is required"
        );

        if (!expiresAt.isAfter(createdAt)) {

            throw new IllegalArgumentException(
                    "Expiration must be after creation"
            );
        }

        if ((revokedAt == null) != (revocationReason == null)) {

            throw new IllegalArgumentException(
                    "Revocation timestamp and reason must coexist"
            );
        }

        if (revokedAt != null
                && revokedAt.isBefore(createdAt)) {

            throw new IllegalArgumentException(
                    "Revocation cannot precede creation"
            );
        }

        this.revokedAt = revokedAt;

        this.revocationReason = revocationReason;
    }

    public static RefreshTokenFamily restore(
            UUID id,
            UUID userId,
            Instant createdAt,
            Instant expiresAt,
            Instant revokedAt,
            RefreshTokenRevocationReason revocationReason
    ) {

        return new RefreshTokenFamily(
                id,
                userId,
                createdAt,
                expiresAt,
                revokedAt,
                revocationReason
        );
    }

    public boolean isExpired(Instant now) {

        Objects.requireNonNull(
                now,
                "Current timestamp is required"
        );

        return !now.isBefore(expiresAt);
    }

    public boolean isRevoked() {

        return revokedAt != null;
    }

    public boolean isActive(Instant now) {

        Objects.requireNonNull(
                now,
                "Current timestamp is required"
        );

        return !now.isBefore(createdAt)
                && !isRevoked()
                && !isExpired(now);
    }

    public void revoke(
            RefreshTokenRevocationReason reason,
            Instant now
    ) {

        Objects.requireNonNull(
                reason,
                "Revocation reason is required"
        );

        Objects.requireNonNull(
                now,
                "Revocation timestamp is required"
        );

        if (now.isBefore(createdAt)) {

            throw new IllegalArgumentException(
                    "Revocation cannot precede creation"
            );
        }

        if (isRevoked()) {
            return;
        }

        this.revokedAt = now;

        this.revocationReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public RefreshTokenRevocationReason getRevocationReason() {
        return revocationReason;
    }

    @Override
    public String toString() {

        return "RefreshTokenFamily[id=" + id
                + ", revoked=" + isRevoked()
                + "]";
    }
}

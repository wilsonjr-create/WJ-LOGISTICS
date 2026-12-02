package com.wjlogistics.backend.identity.domain.security;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

public final class RefreshToken {

    private static final Pattern HASH_PATTERN =
            Pattern.compile("^[a-f0-9]{64}$");

    private final UUID id;

    private final UUID familyId;

    private final String tokenHash;

    private final Instant createdAt;

    private final Instant expiresAt;

    private Instant consumedAt;

    public RefreshToken(
            UUID familyId,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt
    ) {

        this(
                UUID.randomUUID(),
                familyId,
                tokenHash,
                createdAt,
                expiresAt,
                null
        );
    }

    private RefreshToken(
            UUID id,
            UUID familyId,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt,
            Instant consumedAt
    ) {

        this.id = Objects.requireNonNull(
                id,
                "Token ID is required"
        );

        this.familyId = Objects.requireNonNull(
                familyId,
                "Family ID is required"
        );

        this.tokenHash = validateHash(tokenHash);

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

        if (consumedAt != null
                && (consumedAt.isBefore(createdAt)
                || !consumedAt.isBefore(expiresAt))) {

            throw new IllegalArgumentException(
                    "Consumption timestamp is outside token validity"
            );
        }

        this.consumedAt = consumedAt;
    }

    public static RefreshToken restore(
            UUID id,
            UUID familyId,
            String tokenHash,
            Instant createdAt,
            Instant expiresAt,
            Instant consumedAt
    ) {

        return new RefreshToken(
                id,
                familyId,
                tokenHash,
                createdAt,
                expiresAt,
                consumedAt
        );
    }

    private static String validateHash(String tokenHash) {

        Objects.requireNonNull(
                tokenHash,
                "Token hash is required"
        );

        if (!HASH_PATTERN.matcher(tokenHash).matches()) {

            throw new IllegalArgumentException(
                    "Invalid refresh token hash format"
            );
        }

        return tokenHash;
    }

    public boolean isExpired(Instant now) {

        Objects.requireNonNull(
                now,
                "Current timestamp is required"
        );

        return !now.isBefore(expiresAt);
    }

    public boolean isConsumed() {

        return consumedAt != null;
    }

    public boolean isUsable(Instant now) {

        Objects.requireNonNull(
                now,
                "Current timestamp is required"
        );

        return !now.isBefore(createdAt)
                && !isConsumed()
                && !isExpired(now);
    }

    public void consume(Instant now) {

        Objects.requireNonNull(
                now,
                "Consumption timestamp is required"
        );

        if (isConsumed()) {

            throw new IllegalStateException(
                    "Refresh token has already been consumed"
            );
        }

        if (!isUsable(now)) {

            throw new IllegalStateException(
                    "Refresh token is outside its validity period"
            );
        }

        this.consumedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getFamilyId() {
        return familyId;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }

    @Override
    public String toString() {

        return "RefreshToken[id=" + id
                + ", tokenHash=REDACTED"
                + ", consumed=" + isConsumed()
                + "]";
    }
}

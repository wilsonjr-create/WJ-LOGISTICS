package com.wjlogistics.backend.identity.demo.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A temporary synthetic workspace lease, not a private user account.
 */
public record DemoSession(
        UUID workspaceId,
        Instant createdAt,
        Instant expiresAt
) {

    public DemoSession {
        Objects.requireNonNull(workspaceId, "Workspace ID is required");
        Objects.requireNonNull(createdAt, "Creation time is required");
        Objects.requireNonNull(expiresAt, "Expiration time is required");

        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException(
                    "Expiration must follow creation");
        }
    }
}

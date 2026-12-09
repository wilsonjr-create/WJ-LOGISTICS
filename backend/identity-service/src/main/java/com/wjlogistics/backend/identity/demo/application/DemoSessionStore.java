package com.wjlogistics.backend.identity.demo.application;

import com.wjlogistics.backend.identity.demo.domain.DemoSession;

import java.time.Instant;
import java.util.Optional;

public interface DemoSessionStore {

    /**
     * Atomically reserves capacity and persists a new lease.
     */
    boolean reserve(
            DemoSession session,
            String credentialDigest,
            int maximumActiveSessions
    );

    Optional<DemoSession> findActive(
            String credentialDigest,
            Instant now
    );

    boolean revoke(
            String credentialDigest,
            Instant now
    );
}

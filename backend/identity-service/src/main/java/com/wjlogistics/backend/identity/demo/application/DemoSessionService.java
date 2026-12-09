package com.wjlogistics.backend.identity.demo.application;

import com.wjlogistics.backend.identity.demo.domain.DemoSession;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Application use cases for the isolated public demonstration.
 *
 * This service is deliberately not registered as a Spring bean yet.
 * It must be wired exclusively to a dedicated demo persistence context.
 */
public final class DemoSessionService {

    public static final Duration SESSION_TTL = Duration.ofMinutes(30);
    public static final int DEFAULT_CAPACITY = 20;

    private static final String PREFIX = "wj_demo_";

    private static final Pattern CREDENTIAL_PATTERN =
            Pattern.compile("^wj_demo_[A-Za-z0-9_-]{43}$");

    private final DemoSessionStore store;
    private final Clock clock;
    private final int maximumActiveSessions;
    private final SecureRandom random = new SecureRandom();

    public DemoSessionService(
            DemoSessionStore store,
            Clock clock,
            int maximumActiveSessions
    ) {
        this.store = Objects.requireNonNull(
                store, "Demo store is required");

        this.clock = Objects.requireNonNull(
                clock, "Clock is required");

        if (maximumActiveSessions < 1) {
            throw new IllegalArgumentException(
                    "Demo capacity must be positive");
        }

        this.maximumActiveSessions = maximumActiveSessions;
    }

    public Optional<IssuedDemoSession> issue() {

        Instant createdAt = now();

        var session = new DemoSession(
                UUID.randomUUID(),
                createdAt,
                createdAt.plus(SESSION_TTL)
        );

        byte[] entropy = new byte[32];
        random.nextBytes(entropy);

        String credential = PREFIX
                + Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString(entropy);

        boolean reserved = store.reserve(
                session,
                digest(credential),
                maximumActiveSessions
        );

        if (!reserved) {
            return Optional.empty();
        }

        return Optional.of(
                new IssuedDemoSession(session, credential)
        );
    }

    public Optional<DemoSession> authorize(String credential) {

        if (!validCredential(credential)) {
            return Optional.empty();
        }

        return store.findActive(
                digest(credential),
                now()
        );
    }

    public boolean revoke(String credential) {

        if (!validCredential(credential)) {
            return false;
        }

        return store.revoke(
                digest(credential),
                now()
        );
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static boolean validCredential(String credential) {
        return credential != null
                && CREDENTIAL_PATTERN.matcher(credential).matches();
    }

    private static String digest(String credential) {

        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(credential.getBytes(StandardCharsets.US_ASCII));

            return HexFormat.of().formatHex(bytes);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "SHA-256 is unavailable", exception);
        }
    }
}

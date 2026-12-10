package com.wjlogistics.demo.http;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

/**
 * Process-local, bounded admission protection.
 * Does not retain visitor identities or credentials.
 */
final class DemoAdmissionRateLimiter {

    static final int MAX_ATTEMPTS = 30;

    static final long WINDOW_NANOS =
            TimeUnit.MINUTES.toNanos(1);

    private static final long SECOND_NANOS =
            TimeUnit.SECONDS.toNanos(1);

    private final LongSupplier ticker;

    private final ArrayDeque<Long> attempts =
            new ArrayDeque<>(MAX_ATTEMPTS);

    DemoAdmissionRateLimiter() {
        this(System::nanoTime);
    }

    DemoAdmissionRateLimiter(LongSupplier ticker) {
        this.ticker = Objects.requireNonNull(ticker);
    }

    synchronized long retryAfterSeconds() {

        long now = ticker.getAsLong();

        while (!attempts.isEmpty()
                && now - attempts.peekFirst() >= WINDOW_NANOS) {

            attempts.removeFirst();
        }

        if (attempts.size() < MAX_ATTEMPTS) {
            attempts.addLast(now);
            return 0;
        }

        long remaining =
                WINDOW_NANOS - (now - attempts.peekFirst());

        return 1 + (remaining - 1) / SECOND_NANOS;
    }
}
package com.wjlogistics.gateway.security;

import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.concurrent.TimeUnit;

/** Bounded, process-local admission quotas for trusted socket peers. */
final class DemoPeerRateLimiter {

    static final int LIMIT = 3;
    static final int MAX_PEERS = 1024;
    static final long WINDOW = TimeUnit.MINUTES.toNanos(1);
    private static final long SECOND = TimeUnit.SECONDS.toNanos(1);

    private final LongSupplier ticker;
    private final int maxPeers;
    private final Map<InetAddress, ArrayDeque<Long>> peers = new HashMap<>();

    DemoPeerRateLimiter() {
        this(System::nanoTime, MAX_PEERS);
    }

    DemoPeerRateLimiter(LongSupplier ticker, int maxPeers) {
        this.ticker = Objects.requireNonNull(ticker);
        if (maxPeers < 1) throw new IllegalArgumentException("Invalid peer limit");
        this.maxPeers = maxPeers;
    }

    synchronized long retryAfterSeconds(InetAddress peer) {
        Objects.requireNonNull(peer);
        long now = ticker.getAsLong();

        var attempts = peers.get(peer);

        if (attempts == null) {
            peers.values().removeIf(q -> now - q.getLast() >= WINDOW);

            if (peers.size() >= maxPeers) return 60;

            attempts = new ArrayDeque<>(LIMIT);
            peers.put(peer, attempts);
        }

        while (!attempts.isEmpty()
                && now - attempts.getFirst() >= WINDOW) {
            attempts.removeFirst();
        }

        if (attempts.size() < LIMIT) {
            attempts.addLast(now);
            return 0;
        }

        long remaining = WINDOW - (now - attempts.getFirst());
        return 1 + (remaining - 1) / SECOND;
    }
}
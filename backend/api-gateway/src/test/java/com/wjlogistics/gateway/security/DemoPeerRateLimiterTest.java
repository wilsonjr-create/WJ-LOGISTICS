package com.wjlogistics.gateway.security;

import org.junit.jupiter.api.Test;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

class DemoPeerRateLimiterTest {

    private final AtomicLong clock = new AtomicLong();
    private final DemoPeerRateLimiter limiter =
            new DemoPeerRateLimiter(clock::get, 2);

    private InetAddress ip(int n) throws Exception {
        return InetAddress.getByAddress(new byte[]{10, 0, 0, (byte)n});
    }

    private void exhaust(InetAddress peer) {
        for (int i = 0; i < 3; i++)
            assertEquals(0L, limiter.retryAfterSeconds(peer));
    }

    @Test void enforcesIndividualQuota() throws Exception {
        exhaust(ip(1));
        assertEquals(60L, limiter.retryAfterSeconds(ip(1)));
    }

    @Test void keepsPeersIndependent() throws Exception {
        exhaust(ip(1));
        assertEquals(0L, limiter.retryAfterSeconds(ip(2)));
        assertEquals(0L, new DemoPeerRateLimiter().retryAfterSeconds(ip(1)));
    }

    @Test void expiresAtExactBoundary() throws Exception {
        exhaust(ip(1));
        clock.set(DemoPeerRateLimiter.WINDOW - 1);
        assertEquals(1L, limiter.retryAfterSeconds(ip(1)));
        clock.incrementAndGet();
        exhaust(ip(1));
    }

    @Test void expiresStaggeredAttempts() throws Exception {
        assertEquals(0L, limiter.retryAfterSeconds(ip(1)));
        clock.set(TimeUnit.SECONDS.toNanos(10));
        assertEquals(0L, limiter.retryAfterSeconds(ip(1)));
        assertEquals(0L, limiter.retryAfterSeconds(ip(1)));
        assertEquals(50L, limiter.retryAfterSeconds(ip(1)));
        clock.set(DemoPeerRateLimiter.WINDOW);
        assertEquals(0L, limiter.retryAfterSeconds(ip(1)));
        assertEquals(10L, limiter.retryAfterSeconds(ip(1)));
    }

    @Test void rejectionDoesNotExtendWindow() throws Exception {
        exhaust(ip(1));
        clock.set(TimeUnit.SECONDS.toNanos(59));
        for (int i = 0; i < 100; i++)
            assertEquals(1L, limiter.retryAfterSeconds(ip(1)));
        clock.set(DemoPeerRateLimiter.WINDOW);
        assertEquals(0L, limiter.retryAfterSeconds(ip(1)));
    }

    @Test void boundsPeerStorageWithoutEvictingActivePeers() throws Exception {
        exhaust(ip(1));
        exhaust(ip(2));
        assertEquals(60L, limiter.retryAfterSeconds(ip(3)));
        assertEquals(60L, limiter.retryAfterSeconds(ip(1)));
        clock.set(DemoPeerRateLimiter.WINDOW);
        assertEquals(0L, limiter.retryAfterSeconds(ip(3)));
    }

    @Test void rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException.class,
                () -> new DemoPeerRateLimiter(clock::get, 0));
        assertThrows(NullPointerException.class,
                () -> new DemoPeerRateLimiter(null, 2));
        assertThrows(NullPointerException.class,
                () -> limiter.retryAfterSeconds(null));
    }

    @Test void handlesConcurrentAdmission() throws Exception {
        var peer = ip(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var tasks = new ArrayList<Future<Long>>();
            for (int i = 0; i < 100; i++)
                tasks.add(executor.submit(() -> limiter.retryAfterSeconds(peer)));
            int admitted = 0;
            for (var task : tasks) {
                long result = task.get(10, TimeUnit.SECONDS);
                if (result == 0) admitted++;
                else assertEquals(60L, result);
            }
            assertEquals(3, admitted);
        }
    }
}
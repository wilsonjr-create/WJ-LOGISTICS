package com.wjlogistics.demo.http;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class DemoAdmissionRateLimiterTest {

    private static final long WINDOW =
            DemoAdmissionRateLimiter.WINDOW_NANOS;

    private static void exhaust(DemoAdmissionRateLimiter limiter) {
        for (int i = 0; i < 30; i++) {
            assertEquals(0L, limiter.retryAfterSeconds());
        }
    }

    @Test
    void allowsExactlyThirtyAttempts() {
        var clock = new AtomicLong();
        var limiter = new DemoAdmissionRateLimiter(clock::get);

        exhaust(limiter);

        assertEquals(60L, limiter.retryAfterSeconds());
    }

    @Test
    void releasesAttemptsAtExactWindowBoundary() {
        var clock = new AtomicLong();
        var limiter = new DemoAdmissionRateLimiter(clock::get);

        exhaust(limiter);

        clock.set(WINDOW - 1);
        assertEquals(1L, limiter.retryAfterSeconds());

        clock.set(WINDOW);
        exhaust(limiter);
        assertEquals(60L, limiter.retryAfterSeconds());
    }

    @Test
    void expiresStaggeredAttemptsIndividually() {
        var clock = new AtomicLong();
        var limiter = new DemoAdmissionRateLimiter(clock::get);

        assertEquals(0L, limiter.retryAfterSeconds());

        clock.set(TimeUnit.SECONDS.toNanos(10));

        for (int i = 0; i < 29; i++) {
            assertEquals(0L, limiter.retryAfterSeconds());
        }

        assertEquals(50L, limiter.retryAfterSeconds());

        clock.set(WINDOW);

        assertEquals(0L, limiter.retryAfterSeconds());
        assertEquals(10L, limiter.retryAfterSeconds());
    }

    @Test
    void rejectedAttemptsDoNotExtendWindow() {
        var clock = new AtomicLong();
        var limiter = new DemoAdmissionRateLimiter(clock::get);

        exhaust(limiter);

        for (int i = 0; i < 100; i++) {
            assertEquals(60L, limiter.retryAfterSeconds());
        }

        clock.set(TimeUnit.SECONDS.toNanos(59));
        assertEquals(1L, limiter.retryAfterSeconds());

        clock.set(WINDOW);
        assertEquals(0L, limiter.retryAfterSeconds());
    }

    @Test
    void supportsMonotonicClockWraparound() {
        var clock = new AtomicLong(Long.MAX_VALUE - 10);
        var limiter = new DemoAdmissionRateLimiter(clock::get);

        exhaust(limiter);

        clock.addAndGet(WINDOW - 1);
        assertEquals(1L, limiter.retryAfterSeconds());

        clock.incrementAndGet();
        assertEquals(0L, limiter.retryAfterSeconds());
    }

    @Test
    void isolatesIndependentLimiterInstances() {
        var clock = new AtomicLong();

        var first = new DemoAdmissionRateLimiter(clock::get);
        var second = new DemoAdmissionRateLimiter(clock::get);

        exhaust(first);

        assertEquals(60L, first.retryAfterSeconds());
        assertEquals(0L, second.retryAfterSeconds());
    }

    @Test
    void enforcesExactLimitUnderConcurrentAdmission()
            throws Exception {

        var clock = new AtomicLong();
        var limiter = new DemoAdmissionRateLimiter(clock::get);
        var start = new CountDownLatch(1);

        try (var executor =
                     Executors.newVirtualThreadPerTaskExecutor()) {

            var futures = new ArrayList<Future<Long>>();

            for (int i = 0; i < 100; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return limiter.retryAfterSeconds();
                }));
            }

            start.countDown();

            int admitted = 0;
            int rejected = 0;

            for (var future : futures) {
                long result = future.get(10, TimeUnit.SECONDS);

                if (result == 0) {
                    admitted++;
                } else {
                    assertEquals(60L, result);
                    rejected++;
                }
            }

            assertEquals(30, admitted);
            assertEquals(70, rejected);
        }
    }
}
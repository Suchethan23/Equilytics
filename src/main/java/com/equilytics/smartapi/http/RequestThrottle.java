package com.equilytics.smartapi.http;

import com.equilytics.smartapi.exception.SmartApiException;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

// Keeps calls at least 'minGap' apart, so a loop over many stocks cannot hit Angel One's rate limit.
public class RequestThrottle {

    private final long minGapNanos;
    private final Runnable reserveBudget;
    private long nextSlotNanos;   // guarded by "this"

    public RequestThrottle(Duration minGap) { this(minGap, () -> {}); }

    public RequestThrottle(Duration minGap, Runnable reserveBudget) {
        if (minGap == null || minGap.isNegative()) {
            throw new IllegalArgumentException("minGap must not be negative");
        }
        this.reserveBudget = java.util.Objects.requireNonNull(reserveBudget);
        this.minGapNanos = minGap.toNanos();
        this.nextSlotNanos = System.nanoTime();
    }

    // Blocks until it is this caller's turn. Every caller reserves the next free slot,
    // so several threads queue up in order instead of all firing at once.
    public void acquire() {
        long waitNanos;
        synchronized (this) {
            long now = System.nanoTime();
            long slot = (nextSlotNanos - now > 0) ? nextSlotNanos : now;
            nextSlotNanos = slot + minGapNanos;
            waitNanos = slot - now;
        }
        if (waitNanos > 0) {
            try {
                TimeUnit.NANOSECONDS.sleep(waitNanos);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new SmartApiException("Interrupted while waiting for the rate limit", e);
            }
        }
        reserveBudget.run();
    }
}
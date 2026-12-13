package com.vabanque.timesync;

import org.springframework.stereotype.Component;

/**
 * Server time in epoch milliseconds with sub-millisecond precision.
 * Anchored to the wall clock once at startup and advanced by {@link System#nanoTime()},
 * so it never jumps when the OS adjusts its clock.
 */
@Component
public class ServerClock {

    private final long epochAtStartNanos = System.currentTimeMillis() * 1_000_000L;
    private final long monoAtStart = System.nanoTime();

    public double nowMs() {
        return (epochAtStartNanos + (System.nanoTime() - monoAtStart)) / 1e6;
    }
}

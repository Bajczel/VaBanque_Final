package com.vabanque.engine;

/**
 * Server-side estimate of one connection's clock.
 *
 * @param offsetMs serverTime ≈ clientTime + offsetMs (same convention as the frontend)
 * @param rttMs    median round-trip time
 * @param jitterMs robust RTT spread (1.4826 × MAD)
 * @param samples  number of samples in the window
 */
public record ClockProfile(double offsetMs, double rttMs, double jitterMs, int samples) {

    public static final int READY_SAMPLES = 5;

    /** No samples yet: no offset correction and no latency compensation. */
    public static final ClockProfile NONE = new ClockProfile(0, 0, 0, 0);

    public boolean ready() {
        return samples >= READY_SAMPLES;
    }
}

package com.vabanque.auth;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing: after {@link #MAX_FAILURES} failed logins to one account (or from one
 * IP address) within {@link #WINDOW}, further attempts are refused until the window passes.
 * In memory: a restart resets it, which is fine for a single server.
 */
@Component
public class LoginThrottle {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    /** More attempts from one address: several hosts may share it (e.g. one home network). */
    static final int MAX_FAILURES_PER_ADDRESS = 30;

    private final Clock clock;
    private final ConcurrentHashMap<String, Failures> failures = new ConcurrentHashMap<>();

    public LoginThrottle(Clock clock) {
        this.clock = clock;
    }

    public boolean isBlocked(String usernameKey, String address) {
        Instant now = clock.instant();
        return count("u:" + usernameKey, now) >= MAX_FAILURES
                || count("a:" + address, now) >= MAX_FAILURES_PER_ADDRESS;
    }

    public void recordFailure(String usernameKey, String address) {
        Instant now = clock.instant();
        add("u:" + usernameKey, now);
        add("a:" + address, now);
        if (failures.size() > 10_000) {
            failures.values().removeIf(f -> f.expired(now));
        }
    }

    public void recordSuccess(String usernameKey) {
        failures.remove("u:" + usernameKey);
    }

    private int count(String key, Instant now) {
        Failures f = failures.get(key);
        return f == null || f.expired(now) ? 0 : f.count();
    }

    private void add(String key, Instant now) {
        failures.compute(key, (k, f) -> f == null || f.expired(now) ? new Failures(1, now) : new Failures(f.count() + 1, f.since()));
    }

    private record Failures(int count, Instant since) {
        boolean expired(Instant now) {
            return now.isAfter(since.plus(WINDOW));
        }
    }
}

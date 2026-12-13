package com.vabanque.timesync;

import com.vabanque.engine.ClockLookup;
import com.vabanque.engine.ClockProfile;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * Server-side clock profiles. Every PONG the server sends is
 * remembered; the client acknowledges it with its receive time {@code t3} in the next PING, which
 * gives the server the same four timestamps the client uses. Per session: last 16 samples,
 * offset of the lowest-RTT sample, median RTT, MAD jitter.
 */
@Service
public class ClockSyncService implements ClockLookup {

    private static final int WINDOW_SIZE = 16;
    private static final int MAX_PENDING = 32;
    private static final double MAX_RTT_MS = 2000;

    private final ConcurrentMap<String, Tracker> trackers = new ConcurrentHashMap<>();

    public void recordPong(String sessionId, long seq, double t0, double t1, double t2) {
        trackers.computeIfAbsent(sessionId, id -> new Tracker()).recordPong(seq, t0, t1, t2);
    }

    public void acknowledge(String sessionId, long seq, double t3) {
        Tracker tracker = trackers.get(sessionId);
        if (tracker != null) {
            tracker.acknowledge(seq, t3);
        }
    }

    @Override
    public ClockProfile profile(String sessionId) {
        if (sessionId == null) {
            return ClockProfile.NONE;
        }
        Tracker tracker = trackers.get(sessionId);
        return tracker == null ? ClockProfile.NONE : tracker.profile;
    }

    public void remove(String sessionId) {
        trackers.remove(sessionId);
    }

    private static final class Tracker {

        private record Pong(double t0, double t1, double t2) {
        }

        private record Sample(double rtt, double offset) {
        }

        private final Map<Long, Pong> pending = new LinkedHashMap<>();
        private final Deque<Sample> window = new ArrayDeque<>();
        private volatile ClockProfile profile = ClockProfile.NONE;

        synchronized void recordPong(long seq, double t0, double t1, double t2) {
            pending.put(seq, new Pong(t0, t1, t2));
            if (pending.size() > MAX_PENDING) {
                pending.remove(pending.keySet().iterator().next());
            }
        }

        /** Only PONGs this server actually sent count; the client cannot invent samples. */
        synchronized void acknowledge(long seq, double t3) {
            Pong pong = pending.remove(seq);
            if (pong == null) {
                return;
            }
            double rtt = (t3 - pong.t0) - (pong.t2 - pong.t1);
            if (rtt < 0 || rtt > MAX_RTT_MS) {
                return;
            }
            // serverTime ≈ clientTime + offset
            double offset = ((pong.t1 - pong.t0) + (pong.t2 - t3)) / 2;
            window.addLast(new Sample(rtt, offset));
            if (window.size() > WINDOW_SIZE) {
                window.removeFirst();
            }
            profile = estimate();
        }

        private ClockProfile estimate() {
            Sample best = window.stream().min((a, b) -> Double.compare(a.rtt, b.rtt)).orElseThrow();
            double[] rtts = window.stream().mapToDouble(Sample::rtt).toArray();
            double median = median(rtts);
            double mad = median(Arrays.stream(rtts).map(r -> Math.abs(r - median)).toArray());
            return new ClockProfile(best.offset, median, 1.4826 * mad, window.size());
        }

        private static double median(double[] values) {
            double[] sorted = values.clone();
            Arrays.sort(sorted);
            int mid = sorted.length / 2;
            return sorted.length % 2 == 1 ? sorted[mid] : (sorted[mid - 1] + sorted[mid]) / 2;
        }
    }
}

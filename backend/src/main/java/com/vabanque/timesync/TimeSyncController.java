package com.vabanque.timesync;

import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import static com.vabanque.ws.ReceiveTimestampInterceptor.RECEIVED_AT_HEADER;

/**
 * NTP-like clock synchronisation. The client sends {@code /app/time/ping} with its local send time
 * {@code t0}; the server answers on {@code /user/queue/time} with {@code t1} (receive time, taken
 * in the inbound interceptor) and {@code t2} (send time). The client records {@code t3} on receipt and computes:
 * <pre>
 *   rtt    = (t3 - t0) - (t2 - t1)
 *   offset = ((t1 - t0) + (t2 - t3)) / 2      // serverTime ≈ clientTime + offset
 * </pre>
 * The next PING carries {@code ack: {seq, t3}} of the previous PONG, so {@link ClockSyncService}
 * can compute the same sample on the server. The handler does not touch room state.
 */
@Controller
public class TimeSyncController {

    private final ServerClock clock;
    private final ClockSyncService clockSync;

    public TimeSyncController(ServerClock clock, ClockSyncService clockSync) {
        this.clock = clock;
        this.clockSync = clockSync;
    }

    @MessageMapping("/time/ping")
    @SendToUser(destinations = "/queue/time", broadcast = false)
    public TimePong ping(TimePing ping, @Header(RECEIVED_AT_HEADER) double receivedAt,
                         SimpMessageHeaderAccessor headers) {
        String sessionId = headers.getSessionId();
        if (ping.ack() != null) {
            clockSync.acknowledge(sessionId, ping.ack().seq(), ping.ack().t3());
        }
        double sentAt = clock.nowMs();
        clockSync.recordPong(sessionId, ping.seq(), ping.t0(), receivedAt, sentAt);
        return new TimePong("PONG", ping.seq(), ping.t0(), receivedAt, sentAt);
    }

    /**
     * @param t0  client send time (client monotonic clock, epoch ms)
     * @param ack receive time of the previous PONG, if any
     */
    public record TimePing(long seq, double t0, Ack ack) {
    }

    public record Ack(long seq, double t3) {
    }

    /**
     * @param t1 server receive time
     * @param t2 server send time
     */
    public record TimePong(String type, long seq, double t0, double t1, double t2) {
    }
}

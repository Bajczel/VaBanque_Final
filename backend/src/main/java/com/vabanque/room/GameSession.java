package com.vabanque.room;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.engine.Effects;
import com.vabanque.engine.GameEngine;
import com.vabanque.timesync.ServerClock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Room actor: owns one {@link GameEngine} and runs every command and timer for it through a
 * serial mailbox, then publishes the effects in order (replies → state → events → timers).
 * Engine state is confined to the mailbox, so it needs no locks, and broadcasts leave in exactly
 * the order the state changed.
 */
public final class GameSession {

    private static final Logger log = LoggerFactory.getLogger(GameSession.class);

    /** One engine operation, executed on the mailbox. {@code now} is the server clock at execution. */
    @FunctionalInterface
    public interface Command {
        void apply(GameEngine engine, double now, Effects fx);
    }

    /**
     * Who sent a command; replies and errors go to {@code userName}.
     * {@link #SYSTEM} is used for timers and disconnects (no replies).
     */
    public record Caller(String sessionId, String userName, String cmdId) {
        public static final Caller SYSTEM = new Caller(null, null, null);
    }

    private final GameEngine engine;
    private final Executor mailbox;
    private final ScheduledExecutorService timers;
    private final RoomPublisher publisher;
    private final ServerClock serverClock;
    private final Clock wallClock;
    private final String hostKey;
    private Instant lastActivity;
    private boolean closed;

    GameSession(GameEngine engine, String hostKey, RoomRuntime runtime, RoomPublisher publisher,
                ServerClock serverClock, Clock wallClock) {
        this.engine = engine;
        this.hostKey = hostKey;
        this.mailbox = new SerialExecutor(runtime.mailboxExecutor());
        this.timers = runtime.timers();
        this.publisher = publisher;
        this.serverClock = serverClock;
        this.wallClock = wallClock;
        this.lastActivity = wallClock.instant();
    }

    public String roomId() {
        return engine.roomId();
    }

    public String hostKey() {
        return hostKey;
    }

    public void submit(Caller caller, Command command) {
        mailbox.execute(() -> run(caller, command));
    }

    /**
     * Closes the room if nobody is connected and nothing happened since {@code cutoff}.
     * Runs on the mailbox, so a join queued before the check still lands in an open room,
     * and every command queued after it is rejected with ROOM_NOT_FOUND.
     */
    CompletableFuture<Boolean> closeIfIdle(Instant cutoff) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        mailbox.execute(() -> {
            if (!closed && engine.connectedPlayerCount() == 0 && !engine.hostAttached()
                    && lastActivity.isBefore(cutoff)) {
                closed = true;
            }
            result.complete(closed);
        });
        return result;
    }

    private void run(Caller caller, Command command) {
        if (closed) {
            replyError(caller, ErrorCode.ROOM_NOT_FOUND, "Pokój " + roomId() + " nie istnieje.");
            return;
        }
        long versionBefore = engine.stateVersion();
        Effects fx = new Effects();
        try {
            command.apply(engine, serverClock.nowMs(), fx);
        } catch (GameException e) {
            replyError(caller, e.code(), e.getMessage());
            return;
        } catch (RuntimeException e) {
            log.error("Command failed in room {}", roomId(), e);
            replyError(caller, ErrorCode.INTERNAL_ERROR, "Błąd serwera.");
            return;
        }
        lastActivity = wallClock.instant();
        flush(caller, fx, versionBefore);
    }

    private void flush(Caller caller, Effects fx, long versionBefore) {
        long version = engine.stateVersion();
        for (Effects.Reply reply : fx.replies()) {
            publisher.toUser(caller.userName(), reply.type(), roomId(), version, caller.cmdId(), reply.payload());
        }
        boolean changed = version != versionBefore;
        if (changed) {
            publisher.publicState(engine.snapshot(false), caller.cmdId());
        }
        if ((changed || fx.hostStateRequested()) && engine.hostUserName() != null) {
            publisher.hostState(engine.hostUserName(), engine.snapshot(true), caller.cmdId());
        }
        for (Effects.Event event : fx.events()) {
            publisher.event(roomId(), version, event.type(), event.payload());
        }
        for (Effects.Timer timer : fx.timers()) {
            long delayMicros = Math.max(0, Math.round((timer.atMs() - serverClock.nowMs()) * 1000));
            timers.schedule(() -> submit(Caller.SYSTEM, (e, now, f) -> e.onTimer(timer.key(), now, f)),
                    delayMicros, TimeUnit.MICROSECONDS);
        }
    }

    private void replyError(Caller caller, ErrorCode code, String message) {
        if (caller.userName() != null) {
            publisher.error(caller.userName(), code, message, caller.cmdId());
        }
    }
}

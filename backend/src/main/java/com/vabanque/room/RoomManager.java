package com.vabanque.room;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.engine.BoardDocument;
import com.vabanque.engine.ClockLookup;
import com.vabanque.engine.GameEngine;
import com.vabanque.engine.GameSettings;
import com.vabanque.timesync.ServerClock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Registry of active rooms, keyed by their 6-digit PIN (= roomId), and of session → room bindings. */
@Service
public class RoomManager {

    private static final Logger log = LoggerFactory.getLogger(RoomManager.class);
    private static final int PIN_ATTEMPTS = 50;

    private final ConcurrentMap<String, GameSession> rooms = new ConcurrentHashMap<>();
    private final ConcurrentMap<String, String> roomIdBySession = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final Clock clock;
    private final RoomProperties properties;
    private final ClockLookup clocks;
    private final RoomRuntime runtime;
    private final RoomPublisher publisher;
    private final ServerClock serverClock;

    public RoomManager(Clock clock, RoomProperties properties, ClockLookup clocks,
                       RoomRuntime runtime, RoomPublisher publisher, ServerClock serverClock) {
        this.clock = clock;
        this.properties = properties;
        this.clocks = clocks;
        this.runtime = runtime;
        this.publisher = publisher;
        this.serverClock = serverClock;
    }

    /** @param board a copy of the board's content; edits made later in the editor do not affect this game */
    public GameSession createRoom(BoardDocument board) {
        String hostKey = newHostKey();
        for (int attempt = 0; attempt < PIN_ATTEMPTS; attempt++) {
            String pin = "%06d".formatted(random.nextInt(1_000_000));
            if (rooms.containsKey(pin)) {
                continue;
            }
            GameEngine engine = new GameEngine(pin, hostKey, board, GameSettings.defaults(), clocks,
                    new SplittableRandom(random.nextLong()));
            GameSession session = new GameSession(engine, hostKey, runtime, publisher, serverClock, clock);
            if (rooms.putIfAbsent(pin, session) == null) {
                log.info("Room {} created", pin);
                return session;
            }
        }
        throw new GameException(ErrorCode.NO_FREE_ROOM_ID, "Nie udało się wygenerować wolnego kodu PIN.");
    }

    public Optional<GameSession> find(String roomId) {
        return Optional.ofNullable(rooms.get(roomId));
    }

    public GameSession require(String roomId) {
        return find(roomId).orElseThrow(() ->
                new GameException(ErrorCode.ROOM_NOT_FOUND, "Pokój " + roomId + " nie istnieje."));
    }

    /** One room per connection: fails if this session already belongs to another room. */
    public void checkNotInOtherRoom(String sessionId, String roomId) {
        String current = roomIdBySession.get(sessionId);
        if (current != null && !current.equals(roomId)) {
            throw new GameException(ErrorCode.ALREADY_IN_ROOM, "To połączenie jest już w pokoju " + current + ".");
        }
    }

    /** Called from the room actor after a successful join / host attach. */
    public void bindSession(String sessionId, String roomId) {
        roomIdBySession.put(sessionId, roomId);
    }

    public void handleDisconnect(String sessionId) {
        String roomId = roomIdBySession.remove(sessionId);
        if (roomId != null) {
            find(roomId).ifPresent(room ->
                    room.submit(GameSession.Caller.SYSTEM, (engine, now, fx) -> engine.disconnect(sessionId)));
        }
    }

    @Scheduled(fixedDelayString = "${vabanque.room.eviction-interval-ms:60000}")
    void evictIdleRooms() {
        Instant cutoff = clock.instant().minus(properties.idleTimeout());
        rooms.values().forEach(room -> room.closeIfIdle(cutoff).thenAccept(closed -> {
            if (closed && rooms.remove(room.roomId(), room)) {
                log.info("Room {} evicted after inactivity", room.roomId());
            }
        }));
    }

    private String newHostKey() {
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

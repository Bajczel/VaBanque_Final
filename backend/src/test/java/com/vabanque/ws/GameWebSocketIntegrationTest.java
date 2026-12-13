package com.vabanque.ws;

import com.fasterxml.jackson.databind.JsonNode;
import com.vabanque.support.HostClient;
import com.vabanque.timesync.ServerClock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class GameWebSocketIntegrationTest {

    private static final long TIMEOUT_S = 5;

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ServerClock serverClock;

    private final WebSocketStompClient stompClient = createClient();
    private final List<StompSession> sessions = new ArrayList<>();
    /** Every test connection is subscribed to its PONG queue; pongs double as an ordering barrier. */
    private final Map<StompSession, BlockingQueue<JsonNode>> pongQueues = new HashMap<>();
    private long barrierSeq = -1;

    @AfterEach
    void disconnectAll() {
        sessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
    }

    @Test
    void pingIsAnsweredWithServerTimestamps() throws Exception {
        StompSession session = connect();
        BlockingQueue<JsonNode> pongs = pongQueues.get(session);

        session.send("/app/time/ping", Map.of("seq", 7, "t0", 1_000.5));

        JsonNode pong = poll(pongs);
        assertThat(pong.get("type").asText()).isEqualTo("PONG");
        assertThat(pong.get("seq").asLong()).isEqualTo(7);
        assertThat(pong.get("t0").asDouble()).isEqualTo(1_000.5);
        assertThat(pong.get("t2").asDouble()).isGreaterThanOrEqualTo(pong.get("t1").asDouble());
    }

    @Test
    void joinBroadcastsUpdatedPlayerListToRoomTopic() throws Exception {
        String roomId = createRoom().get("roomId").asText();
        StompSession observer = connect();
        BlockingQueue<JsonNode> roomTopic = subscribe(observer, "/topic/room/" + roomId);

        StompSession ania = connect();
        BlockingQueue<JsonNode> aniaPrivate = subscribe(ania, "/user/queue/private");
        String cmdId = join(ania, roomId, "Ania");

        JsonNode accepted = poll(aniaPrivate);
        assertThat(accepted.get("type").asText()).isEqualTo("JOIN_ACCEPTED");
        assertThat(accepted.get("inReplyTo").asText()).isEqualTo(cmdId);
        assertThat(accepted.at("/payload/rejoinToken").asText()).isNotBlank();
        String playerId = accepted.at("/payload/playerId").asText();

        JsonNode state = poll(roomTopic);
        assertThat(state.get("type").asText()).isEqualTo("STATE_UPDATE");
        assertThat(state.get("stateVersion").asLong()).isEqualTo(1);
        assertThat(state.at("/payload/phase").asText()).isEqualTo("LOBBY");
        assertThat(state.at("/payload/players/0/id").asText()).isEqualTo(playerId);

        join(connect(), roomId, "Bartek");
        assertThat(poll(roomTopic).at("/payload/players").size()).isEqualTo(2);

        ania.disconnect();
        JsonNode afterLeave = poll(roomTopic);
        assertThat(afterLeave.at("/payload/players").size()).isEqualTo(1);
        assertThat(afterLeave.at("/payload/players/0/nickname").asText()).isEqualTo("Bartek");
    }

    @Test
    void fifthPlayerReceivesRoomFullError() throws Exception {
        String roomId = createRoom().get("roomId").asText();
        StompSession observer = connect();
        BlockingQueue<JsonNode> roomTopic = subscribe(observer, "/topic/room/" + roomId);
        for (int i = 1; i <= 4; i++) {
            join(connect(), roomId, "Gracz" + i);
            poll(roomTopic);
        }

        StompSession fifth = connect();
        BlockingQueue<JsonNode> errors = subscribe(fifth, "/user/queue/errors");
        String cmdId = join(fifth, roomId, "Gracz5");

        JsonNode error = poll(errors);
        assertThat(error.get("type").asText()).isEqualTo("ERROR");
        assertThat(error.at("/payload/code").asText()).isEqualTo("ROOM_FULL");
        assertThat(error.get("inReplyTo").asText()).isEqualTo(cmdId);
        assertThat(roomTopic.poll(300, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    void joiningUnknownRoomReturnsError() throws Exception {
        StompSession session = connect();
        BlockingQueue<JsonNode> errors = subscribe(session, "/user/queue/errors");

        join(session, "000000", "Ania");

        assertThat(poll(errors).at("/payload/code").asText()).isEqualTo("ROOM_NOT_FOUND");
    }

    @Test
    void fullQuestionRoundTripWithBuzzer() throws Exception {
        JsonNode room = createRoom();
        String roomId = room.get("roomId").asText();

        StompSession host = connect();
        BlockingQueue<JsonNode> hostState = subscribe(host, "/user/queue/host");
        BlockingQueue<JsonNode> hostErrors = subscribe(host, "/user/queue/errors");
        BlockingQueue<JsonNode> events = subscribe(host, "/topic/room/" + roomId + "/events");
        command(host, roomId, "host", Map.of("hostKey", "wrong"));
        assertThat(poll(hostErrors).at("/payload/code").asText()).isEqualTo("NOT_HOST");
        command(host, roomId, "host", Map.of("hostKey", room.get("hostKey").asText()));
        assertThat(poll(hostState).get("type").asText()).isEqualTo("HOST_STATE");

        StompSession ania = connect();
        StompSession bartek = connect();
        BlockingQueue<JsonNode> publicState = subscribe(ania, "/topic/room/" + roomId);
        join(ania, roomId, "Ania");
        join(bartek, roomId, "Bartek");
        JsonNode lobby = pollUntil(hostState, s -> s.at("/payload/players").size() == 2);
        String aniaId = lobby.at("/payload/players/0/id").asText();

        command(host, roomId, "start", Map.of());
        JsonNode started = pollUntil(hostState, s -> phase(s).equals("BOARD"));
        String chooserId = started.at("/payload/chooserPlayerId").asText();
        StompSession chooser = chooserId.equals(aniaId) ? ania : bartek;
        StompSession other = chooser == ania ? bartek : ania;

        // Only the drawn chooser may pick; the host may not while the chooser is connected.
        command(host, roomId, "select", Map.of("questionId", "q-0-0-0"));
        assertThat(poll(hostErrors).at("/payload/code").asText()).isEqualTo("NOT_YOUR_TURN");
        BlockingQueue<JsonNode> otherErrors = subscribe(other, "/user/queue/errors");
        command(other, roomId, "select", Map.of("questionId", "q-0-0-0"));
        assertThat(poll(otherErrors).at("/payload/code").asText()).isEqualTo("NOT_YOUR_TURN");

        command(chooser, roomId, "select", Map.of("questionId", "q-0-0-0"));
        JsonNode open = pollUntil(hostState, s -> phase(s).equals("BUZZER_OPEN"));
        assertThat(open.at("/payload/activeQuestion/answer").asText()).isEqualTo("966");
        JsonNode publicOpen = pollUntil(publicState, s -> phase(s).equals("BUZZER_OPEN"));
        assertThat(publicOpen.at("/payload/activeQuestion/answer").isNull()).isTrue();
        double opensAt = open.at("/payload/activeQuestion/opensAt").asDouble();
        assertThat(opensAt - serverClock.nowMs()).as("3 s countdown").isBetween(2500.0, 3000.0);

        Thread.sleep(Math.round(opensAt - serverClock.nowMs()) + 20);
        buzz(ania, roomId, serverClock.nowMs());
        Thread.sleep(10); // inside the 30 ms arbitration window (no clock profiles → minimal window)
        buzz(bartek, roomId, serverClock.nowMs());

        JsonNode answering = pollUntil(hostState, s -> phase(s).equals("ANSWERING"));
        assertThat(answering.at("/payload/activeQuestion/answeringPlayerId").asText()).isEqualTo(aniaId);
        assertThat(answering.at("/payload/activeQuestion/ranking").size()).isEqualTo(2);
        assertThat(pollUntil(events, e -> e.get("type").asText().equals("BUZZ_WINNER"))
                .at("/payload/playerId").asText()).isEqualTo(aniaId);

        command(ania, roomId, "answer", Map.of("questionId", "q-0-0-0", "text", "966 r."));
        assertThat(pollUntil(events, e -> e.get("type").asText().equals("ANSWER_RESULT"))
                .at("/payload/correct").asBoolean()).isTrue();
        JsonNode board = pollUntil(hostState, s -> phase(s).equals("BOARD"));
        assertThat(board.at("/payload/players/0/score").asInt()).isEqualTo(100);
        assertThat(board.at("/payload/chooserPlayerId").asText()).isEqualTo(aniaId);
        assertThat(board.at("/payload/round/categories/0/cells/0/used").asBoolean()).isTrue();
    }

    /**
     * A logged-in host usually has several tabs open, so several WebSocket connections carry the same
     * login cookie. Each connection must still be addressed on its own (/user/queue/**), otherwise
     * HOST_STATE is never delivered.
     */
    @Test
    void hostStateReachesLoggedInHostWithSeveralTabs() throws Exception {
        HostClient account = HostClient.registered(rest);
        JsonNode room = createRoom(account);
        String roomId = room.get("roomId").asText();

        StompSession otherTab = connect(account);
        BlockingQueue<JsonNode> otherTabHostQueue = subscribe(otherTab, "/user/queue/host");
        StompSession hostTab = connect(account);
        BlockingQueue<JsonNode> hostState = subscribe(hostTab, "/user/queue/host");

        String cmdId = command(hostTab, roomId, "host", Map.of("hostKey", room.get("hostKey").asText()));

        JsonNode state = poll(hostState);
        assertThat(state.get("type").asText()).isEqualTo("HOST_STATE");
        assertThat(state.get("inReplyTo").asText()).isEqualTo(cmdId);
        assertThat(otherTabHostQueue.poll(300, TimeUnit.MILLISECONDS)).as("only the attached tab").isNull();
    }

    private static String phase(JsonNode stateMessage) {
        return stateMessage.at("/payload/phase").asText();
    }

    /** Room with the shared sample board (the tests rely on its questions). */
    private JsonNode createRoom() {
        return createRoom(HostClient.registered(rest));
    }

    private JsonNode createRoom(HostClient host) {
        HostClient.sampleOwner(rest); // the sample boards are shared by their owner's account
        String boardId = null;
        for (JsonNode board : host.get("/api/boards").getBody()) {
            if (board.get("title").asText().equals("Plansza przykładowa")) {
                boardId = board.get("id").asText();
            }
        }
        return host.post("/api/rooms", Map.of("boardId", boardId)).getBody();
    }

    private String join(StompSession session, String roomId, String nickname) {
        return command(session, roomId, "join", Map.of("nickname", nickname));
    }

    private void buzz(StompSession session, String roomId, double clientPressTs) {
        command(session, roomId, "buzz", Map.of("questionId", "q-0-0-0", "armId", 1, "clientPressTs", clientPressTs));
    }

    private String command(StompSession session, String roomId, String action, Map<String, Object> payload) {
        String cmdId = UUID.randomUUID().toString();
        session.send("/app/room/" + roomId + "/" + action, Map.of("cmdId", cmdId, "payload", payload));
        return cmdId;
    }

    private StompSession connect() throws Exception {
        return connect(new WebSocketHttpHeaders());
    }

    /** A connection from the browser of a logged-in host (sends the login cookie on the handshake). */
    private StompSession connect(HostClient host) throws Exception {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add(HttpHeaders.COOKIE, host.cookieHeader());
        return connect(headers);
    }

    private StompSession connect(WebSocketHttpHeaders handshakeHeaders) throws Exception {
        StompSession session = stompClient
                .connectAsync("http://localhost:" + port + "/ws-game", handshakeHeaders,
                        new StompSessionHandlerAdapter() {
                        })
                .get(TIMEOUT_S, TimeUnit.SECONDS);
        sessions.add(session);
        pongQueues.put(session, rawSubscribe(session, "/user/queue/time"));
        barrier(session);
        return session;
    }

    /**
     * The simple broker sends no RECEIPT frames, so a PING round trip is used to make sure the
     * subscription is registered: with preserved receive order, the server handles the SUBSCRIBE
     * before the PING that follows it.
     */
    private BlockingQueue<JsonNode> subscribe(StompSession session, String destination) throws Exception {
        BlockingQueue<JsonNode> queue = rawSubscribe(session, destination);
        barrier(session);
        return queue;
    }

    private void barrier(StompSession session) throws InterruptedException {
        BlockingQueue<JsonNode> pongs = pongQueues.get(session);
        long seq = barrierSeq--;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_S);
        while (System.nanoTime() < deadline) {
            session.send("/app/time/ping", Map.of("seq", seq, "t0", 0.0));
            JsonNode pong = pongs.poll(200, TimeUnit.MILLISECONDS);
            while (pong != null) {
                if (pong.get("seq").asLong() == seq) {
                    pongs.clear();
                    return;
                }
                pong = pongs.poll();
            }
        }
        throw new AssertionError("No PONG within " + TIMEOUT_S + "s");
    }

    private static BlockingQueue<JsonNode> rawSubscribe(StompSession session, String destination) {
        BlockingQueue<JsonNode> queue = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return JsonNode.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                queue.add((JsonNode) payload);
            }
        });
        return queue;
    }

    private static JsonNode poll(BlockingQueue<JsonNode> queue) throws InterruptedException {
        JsonNode message = queue.poll(TIMEOUT_S, TimeUnit.SECONDS);
        assertThat(message).as("message received within " + TIMEOUT_S + "s").isNotNull();
        return message;
    }

    /** Skips messages until one matches (intermediate STATE_UPDATEs are expected). */
    private static JsonNode pollUntil(BlockingQueue<JsonNode> queue, Predicate<JsonNode> condition)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_S);
        while (System.nanoTime() < deadline) {
            JsonNode message = queue.poll(100, TimeUnit.MILLISECONDS);
            if (message != null && condition.test(message)) {
                return message;
            }
        }
        throw new AssertionError("No matching message within " + TIMEOUT_S + "s");
    }

    private static WebSocketStompClient createClient() {
        SockJsClient sockJs = new SockJsClient(List.of(new WebSocketTransport(new StandardWebSocketClient())));
        WebSocketStompClient client = new WebSocketStompClient(sockJs);
        client.setMessageConverter(new MappingJackson2MessageConverter());
        return client;
    }
}

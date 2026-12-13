package com.vabanque.ws;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.engine.Effects;
import com.vabanque.engine.GameEngine;
import com.vabanque.room.GameSession;
import com.vabanque.room.RoomManager;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import java.security.Principal;

import static com.vabanque.ws.ReceiveTimestampInterceptor.RECEIVED_AT_HEADER;

/**
 * STOMP room commands: {@code /app/room/{roomId}/...}. Each handler turns the message into an engine
 * command and queues it on the room actor. Business errors from the engine are sent asynchronously
 * to {@code /user/queue/errors} with {@code inReplyTo = cmdId}.
 */
@Controller
public class RoomMessageController {

    private final RoomManager roomManager;

    public RoomMessageController(RoomManager roomManager) {
        this.roomManager = roomManager;
    }

    /** JOIN_ROOM. Success: JOIN_ACCEPTED {playerId, rejoinToken} on /user/queue/private + STATE_UPDATE. */
    @MessageMapping("/room/{roomId}/join")
    public void join(@DestinationVariable String roomId, @Payload ClientCommand<JoinRoomPayload> command,
                     SimpMessageHeaderAccessor headers, Principal principal) {
        JoinRoomPayload payload = payloadOr(command, new JoinRoomPayload(null, null));
        submit(roomId, command, headers, principal, (caller, engine, now, fx) -> {
            roomManager.checkNotInOtherRoom(caller.sessionId(), roomId);
            GameEngine.JoinResult result = engine.join(caller.sessionId(), payload.nickname(), payload.rejoinToken());
            roomManager.bindSession(caller.sessionId(), roomId);
            fx.reply(ServerMessage.JOIN_ACCEPTED, new JoinAccepted(result.playerId(), result.rejoinToken()));
        });
    }

    /** HOST_ATTACH {hostKey}. Success: HOST_STATE on /user/queue/host. */
    @MessageMapping("/room/{roomId}/host")
    public void attachHost(@DestinationVariable String roomId, @Payload ClientCommand<HostKeyPayload> command,
                           SimpMessageHeaderAccessor headers, Principal principal) {
        String hostKey = payloadOr(command, new HostKeyPayload(null)).hostKey();
        submit(roomId, command, headers, principal, (caller, engine, now, fx) -> {
            roomManager.checkNotInOtherRoom(caller.sessionId(), roomId);
            engine.attachHost(hostKey, caller.sessionId(), caller.userName());
            roomManager.bindSession(caller.sessionId(), roomId);
            fx.requestHostState();
        });
    }

    /** REQUEST_SNAPSHOT. Reply: STATE_UPDATE (public projection) on /user/queue/private. */
    @MessageMapping("/room/{roomId}/snapshot")
    public void snapshot(@DestinationVariable String roomId, @Payload ClientCommand<Object> command,
                         SimpMessageHeaderAccessor headers, Principal principal) {
        submit(roomId, command, headers, principal,
                (caller, engine, now, fx) -> fx.reply(ServerMessage.STATE_UPDATE, engine.snapshot(false)));
    }

    @MessageMapping("/room/{roomId}/start")
    public void start(@DestinationVariable String roomId, @Payload ClientCommand<Object> command,
                      SimpMessageHeaderAccessor headers, Principal principal) {
        submit(roomId, command, headers, principal,
                (caller, engine, now, fx) -> engine.start(caller.sessionId(), fx));
    }

    /** SELECT_QUESTION by the chooser (or by the host while the chooser is disconnected). Starts the countdown. */
    @MessageMapping("/room/{roomId}/select")
    public void select(@DestinationVariable String roomId, @Payload ClientCommand<SelectQuestionPayload> command,
                       SimpMessageHeaderAccessor headers, Principal principal) {
        String questionId = payloadOr(command, new SelectQuestionPayload(null)).questionId();
        submit(roomId, command, headers, principal,
                (caller, engine, now, fx) -> engine.selectQuestion(caller.sessionId(), questionId, now, fx));
    }

    /** BUZZ_IN. The server receive time comes from the inbound interceptor, not from the actor. */
    @MessageMapping("/room/{roomId}/buzz")
    public void buzz(@DestinationVariable String roomId, @Payload ClientCommand<BuzzPayload> command,
                     @Header(RECEIVED_AT_HEADER) double receivedAt,
                     SimpMessageHeaderAccessor headers, Principal principal) {
        BuzzPayload buzz = command.payload();
        if (buzz == null || buzz.questionId() == null) {
            throw new GameException(ErrorCode.BAD_REQUEST, "Brak danych zgłoszenia.")
                    .inReplyTo(command.cmdId());
        }
        submit(roomId, command, headers, principal, (caller, engine, now, fx) -> engine.buzz(caller.sessionId(),
                buzz.questionId(), buzz.armId(), buzz.clientPressTs(), receivedAt, fx));
    }

    /** SUBMIT_ANSWER by the answering player; checked automatically. Success: STATE_UPDATE + ANSWER_RESULT event. */
    @MessageMapping("/room/{roomId}/answer")
    public void submitAnswer(@DestinationVariable String roomId, @Payload ClientCommand<SubmitAnswerPayload> command,
                             SimpMessageHeaderAccessor headers, Principal principal) {
        SubmitAnswerPayload answer = payloadOr(command, new SubmitAnswerPayload(null, null));
        submit(roomId, command, headers, principal, (caller, engine, now, fx) ->
                engine.submitAnswer(caller.sessionId(), answer.questionId(), answer.text(), now, fx));
    }

    /** ANSWER_RESULT: manual judgement by the host, before the player submits. */
    @MessageMapping("/room/{roomId}/answer-result")
    public void answerResult(@DestinationVariable String roomId, @Payload ClientCommand<AnswerResultPayload> command,
                             SimpMessageHeaderAccessor headers, Principal principal) {
        AnswerResultPayload result = payloadOr(command, new AnswerResultPayload(null, null, false));
        submit(roomId, command, headers, principal, (caller, engine, now, fx) -> engine.answerResult(
                caller.sessionId(), result.questionId(), result.playerId(), result.correct(), now, fx));
    }

    @MessageMapping("/room/{roomId}/reveal")
    public void reveal(@DestinationVariable String roomId, @Payload ClientCommand<Object> command,
                       SimpMessageHeaderAccessor headers, Principal principal) {
        submit(roomId, command, headers, principal,
                (caller, engine, now, fx) -> engine.reveal(caller.sessionId(), fx));
    }

    @MessageMapping("/room/{roomId}/continue")
    public void continueGame(@DestinationVariable String roomId, @Payload ClientCommand<Object> command,
                             SimpMessageHeaderAccessor headers, Principal principal) {
        submit(roomId, command, headers, principal,
                (caller, engine, now, fx) -> engine.continueGame(caller.sessionId(), now, fx));
    }

    /** SUBMIT_WAGER {amount}: a finalist's secret wager (0 … score). */
    @MessageMapping("/room/{roomId}/wager")
    public void wager(@DestinationVariable String roomId, @Payload ClientCommand<WagerPayload> command,
                      SimpMessageHeaderAccessor headers, Principal principal) {
        WagerPayload wager = command.payload();
        if (wager == null || wager.amount() == null) {
            throw new GameException(ErrorCode.INVALID_WAGER, "Podaj wysokość zakładu.").inReplyTo(command.cmdId());
        }
        submit(roomId, command, headers, principal,
                (caller, engine, now, fx) -> engine.submitWager(caller.sessionId(), wager.amount(), now, fx));
    }

    @FunctionalInterface
    private interface CallerCommand {
        void apply(GameSession.Caller caller, GameEngine engine, double now, Effects fx);
    }

    private void submit(String roomId, ClientCommand<?> command, SimpMessageHeaderAccessor headers,
                        Principal principal, CallerCommand body) {
        GameSession.Caller caller = new GameSession.Caller(headers.getSessionId(), principal.getName(), command.cmdId());
        GameSession room;
        try {
            room = roomManager.require(roomId);
        } catch (GameException e) {
            throw e.inReplyTo(command.cmdId());
        }
        room.submit(caller, (engine, now, fx) -> body.apply(caller, engine, now, fx));
    }

    private static <T> T payloadOr(ClientCommand<T> command, T fallback) {
        return command.payload() == null ? fallback : command.payload();
    }

    public record JoinRoomPayload(String nickname, String rejoinToken) {
    }

    /** @param rejoinToken secret for reconnecting to the same seat (also during a game) */
    public record JoinAccepted(String playerId, String rejoinToken) {
    }

    public record HostKeyPayload(String hostKey) {
    }

    public record SelectQuestionPayload(String questionId) {
    }

    /** @param clientPressTs raw client clock at {@code pointerdown} */
    public record BuzzPayload(String questionId, int armId, double clientPressTs) {
    }

    public record SubmitAnswerPayload(String questionId, String text) {
    }

    public record WagerPayload(Integer amount) {
    }

    public record AnswerResultPayload(String questionId, String playerId, boolean correct) {
    }
}

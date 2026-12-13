package com.vabanque.room;

import com.vabanque.common.ErrorCode;
import com.vabanque.engine.RoomSnapshot;
import com.vabanque.timesync.ServerClock;
import com.vabanque.ws.ServerMessage;
import com.vabanque.ws.WsExceptionHandler.ErrorPayload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Outbound STOMP messages of a room. */
@Component
public class RoomPublisher {

    public static final String ROOM_TOPIC_PREFIX = "/topic/room/";
    public static final String EVENTS_SUFFIX = "/events";
    public static final String PRIVATE_QUEUE = "/queue/private";
    public static final String HOST_QUEUE = "/queue/host";
    public static final String ERRORS_QUEUE = "/queue/errors";

    private final SimpMessagingTemplate messaging;
    private final ServerClock clock;

    public RoomPublisher(SimpMessagingTemplate messaging, ServerClock clock) {
        this.messaging = messaging;
        this.clock = clock;
    }

    public void publicState(RoomSnapshot snapshot, String inReplyTo) {
        messaging.convertAndSend(ROOM_TOPIC_PREFIX + snapshot.roomId(),
                message(ServerMessage.STATE_UPDATE, snapshot.roomId(), snapshot.stateVersion(), inReplyTo, snapshot));
    }

    public void hostState(String hostUserName, RoomSnapshot snapshot, String inReplyTo) {
        messaging.convertAndSendToUser(hostUserName, HOST_QUEUE,
                message(ServerMessage.HOST_STATE, snapshot.roomId(), snapshot.stateVersion(), inReplyTo, snapshot));
    }

    public void event(String roomId, long stateVersion, String type, Object payload) {
        messaging.convertAndSend(ROOM_TOPIC_PREFIX + roomId + EVENTS_SUFFIX,
                message(type, roomId, stateVersion, null, payload));
    }

    public void toUser(String userName, String type, String roomId, long stateVersion, String inReplyTo,
                       Object payload) {
        messaging.convertAndSendToUser(userName, PRIVATE_QUEUE, message(type, roomId, stateVersion, inReplyTo, payload));
    }

    public void error(String userName, ErrorCode code, String text, String inReplyTo) {
        messaging.convertAndSendToUser(userName, ERRORS_QUEUE,
                message(ServerMessage.ERROR, null, null, inReplyTo, new ErrorPayload(code, text)));
    }

    private <T> ServerMessage<T> message(String type, String roomId, Long stateVersion, String inReplyTo, T payload) {
        return new ServerMessage<>(type, roomId, stateVersion, clock.nowMs(), inReplyTo, payload);
    }
}

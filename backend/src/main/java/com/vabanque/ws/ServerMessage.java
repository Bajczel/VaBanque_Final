package com.vabanque.ws;

/**
 * Envelope of every server → client message.
 *
 * @param stateVersion version of the room state this message reflects ({@code null} if not room-related);
 *                     clients drop {@code STATE_UPDATE}s with a version lower than or equal to the one they have
 * @param serverTime   {@code ServerClock} time at which the message was built
 * @param inReplyTo    {@code cmdId} of the command that caused the message, if any
 */
public record ServerMessage<T>(String type,
                               String roomId,
                               Long stateVersion,
                               double serverTime,
                               String inReplyTo,
                               T payload) {

    public static final String STATE_UPDATE = "STATE_UPDATE";
    public static final String HOST_STATE = "HOST_STATE";
    public static final String JOIN_ACCEPTED = "JOIN_ACCEPTED";
    public static final String ERROR = "ERROR";
}

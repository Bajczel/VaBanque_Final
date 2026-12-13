package com.vabanque.common;

/** Business rule violation reported to the client as an {@code ERROR} message. */
public class GameException extends RuntimeException {

    private final ErrorCode code;
    private final String inReplyTo;

    public GameException(ErrorCode code, String message) {
        this(code, message, null);
    }

    private GameException(ErrorCode code, String message, String inReplyTo) {
        super(message);
        this.code = code;
        this.inReplyTo = inReplyTo;
    }

    /** Copy of this exception tied to the client command ({@code cmdId}) that caused it. */
    public GameException inReplyTo(String cmdId) {
        return new GameException(code, getMessage(), cmdId);
    }

    public ErrorCode code() {
        return code;
    }

    public String inReplyTo() {
        return inReplyTo;
    }
}

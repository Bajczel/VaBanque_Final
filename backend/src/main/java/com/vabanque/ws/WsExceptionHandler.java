package com.vabanque.ws;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;
import com.vabanque.timesync.ServerClock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.ControllerAdvice;

/** Turns exceptions from {@code @MessageMapping} handlers into ERROR messages on {@code /user/queue/errors}. */
@ControllerAdvice
public class WsExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(WsExceptionHandler.class);
    private static final String ERRORS_QUEUE = "/queue/errors";

    private final ServerClock clock;

    public WsExceptionHandler(ServerClock clock) {
        this.clock = clock;
    }

    @MessageExceptionHandler(GameException.class)
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public ServerMessage<ErrorPayload> handleGameException(GameException e) {
        return error(e.code(), e.getMessage(), e.inReplyTo());
    }

    @MessageExceptionHandler(MessageConversionException.class)
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public ServerMessage<ErrorPayload> handleBadPayload(MessageConversionException e) {
        return error(ErrorCode.BAD_REQUEST, "Niepoprawny format wiadomości.", null);
    }

    @MessageExceptionHandler(Exception.class)
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public ServerMessage<ErrorPayload> handleUnexpected(Exception e) {
        log.error("Unhandled exception in STOMP handler", e);
        return error(ErrorCode.INTERNAL_ERROR, "Błąd serwera.", null);
    }

    private ServerMessage<ErrorPayload> error(ErrorCode code, String message, String inReplyTo) {
        return new ServerMessage<>(ServerMessage.ERROR, null, null, clock.nowMs(), inReplyTo,
                new ErrorPayload(code, message));
    }

    public record ErrorPayload(ErrorCode code, String message) {
    }
}

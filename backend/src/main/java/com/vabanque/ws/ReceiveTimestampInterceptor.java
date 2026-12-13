package com.vabanque.ws;

import com.vabanque.timesync.ServerClock;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * Stamps every inbound frame with the server receive time ({@value #RECEIVED_AT_HEADER}).
 * {@code preSend} runs on the WebSocket I/O thread, before the message is queued for the
 * inbound thread pool, so the stamp is not affected by server-side queueing.
 */
@Component
public class ReceiveTimestampInterceptor implements ChannelInterceptor {

    public static final String RECEIVED_AT_HEADER = "vbReceivedAt";

    private final ServerClock clock;

    public ReceiveTimestampInterceptor(ServerClock clock) {
        this.clock = clock;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        double receivedAt = clock.nowMs();
        SimpMessageHeaderAccessor accessor =
                MessageHeaderAccessor.getAccessor(message, SimpMessageHeaderAccessor.class);
        if (accessor != null && accessor.isMutable()) {
            accessor.setHeader(RECEIVED_AT_HEADER, receivedAt);
            return message;
        }
        return MessageBuilder.fromMessage(message).setHeader(RECEIVED_AT_HEADER, receivedAt).build();
    }
}

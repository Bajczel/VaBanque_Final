package com.vabanque.ws;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.UUID;

/**
 * Gives every STOMP connection its own anonymous {@link Principal}, so {@code /user/queue/**}
 * destinations address exactly one connection (for all SockJS transports).
 * <p>
 * It also replaces the login of a host taken from the HTTP handshake: a host often has several tabs
 * open, and with a shared user name a {@code /user/...} message would go to all of them (and with
 * preserved publish order Spring fails to send one message to several sessions). In a game the host
 * is identified by the room's host key, not by the login.
 */
@Component
public class SessionPrincipalInterceptor implements ChannelInterceptor {

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
            accessor.setUser(new ConnectionPrincipal(UUID.randomUUID().toString()));
        }
        return message;
    }

    public record ConnectionPrincipal(String name) implements Principal {
        @Override
        public String getName() {
            return name;
        }
    }
}

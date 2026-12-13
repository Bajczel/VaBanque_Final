package com.vabanque.config;

import com.vabanque.ws.ReceiveTimestampInterceptor;
import com.vabanque.ws.SessionPrincipalInterceptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * STOMP over WebSocket (SockJS fallback).
 * <ul>
 *   <li>Client → server: {@code /app/**} (handled by {@code @MessageMapping} controllers)</li>
 *   <li>Server → clients: {@code /topic/**} (room broadcasts), {@code /user/queue/**} (per-session)</li>
 * </ul>
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    public static final String ENDPOINT = "/ws-game";
    public static final String APP_PREFIX = "/app";
    public static final String TOPIC_PREFIX = "/topic";
    public static final String QUEUE_PREFIX = "/queue";
    public static final String USER_PREFIX = "/user";

    private static final long HEARTBEAT_MS = 10_000;
    private static final int MESSAGE_SIZE_LIMIT_BYTES = 8 * 1024;

    private final String[] allowedOrigins;
    private final ReceiveTimestampInterceptor receiveTimestampInterceptor;
    private final SessionPrincipalInterceptor sessionPrincipalInterceptor;
    private final TaskScheduler brokerTaskScheduler;

    public WebSocketConfig(@Value("${vabanque.ws.allowed-origins}") String[] allowedOrigins,
                           ReceiveTimestampInterceptor receiveTimestampInterceptor,
                           SessionPrincipalInterceptor sessionPrincipalInterceptor,
                           @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler brokerTaskScheduler) {
        this.allowedOrigins = allowedOrigins;
        this.receiveTimestampInterceptor = receiveTimestampInterceptor;
        this.sessionPrincipalInterceptor = sessionPrincipalInterceptor;
        this.brokerTaskScheduler = brokerTaskScheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(ENDPOINT)
                .setAllowedOriginPatterns(allowedOrigins)
                .withSockJS();
        // Inbound frames of one session are handled in arrival order (important for buzz/ping sequencing).
        registry.setPreserveReceiveOrder(true);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.setApplicationDestinationPrefixes(APP_PREFIX);
        registry.setUserDestinationPrefix(USER_PREFIX);
        registry.enableSimpleBroker(TOPIC_PREFIX, QUEUE_PREFIX)
                .setHeartbeatValue(new long[]{HEARTBEAT_MS, HEARTBEAT_MS})
                .setTaskScheduler(brokerTaskScheduler);
        // Outbound messages to one session keep publish order (STATE_UPDATE must not be reordered).
        registry.setPreservePublishOrder(true);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        // Timestamp first, so the receive time is taken before any other processing.
        registration.interceptors(receiveTimestampInterceptor, sessionPrincipalInterceptor);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setMessageSizeLimit(MESSAGE_SIZE_LIMIT_BYTES);
    }
}

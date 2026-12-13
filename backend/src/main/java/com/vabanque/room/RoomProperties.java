package com.vabanque.room;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/** @param idleTimeout a room with no connected players and no activity for this long is evicted */
@ConfigurationProperties("vabanque.room")
public record RoomProperties(@DefaultValue("30m") Duration idleTimeout) {
}

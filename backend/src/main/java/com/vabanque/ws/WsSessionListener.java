package com.vabanque.ws;

import com.vabanque.room.RoomManager;
import com.vabanque.timesync.ClockSyncService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class WsSessionListener {

    private final RoomManager roomManager;
    private final ClockSyncService clockSync;

    public WsSessionListener(RoomManager roomManager, ClockSyncService clockSync) {
        this.roomManager = roomManager;
        this.clockSync = clockSync;
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        roomManager.handleDisconnect(event.getSessionId());
        clockSync.remove(event.getSessionId());
    }
}

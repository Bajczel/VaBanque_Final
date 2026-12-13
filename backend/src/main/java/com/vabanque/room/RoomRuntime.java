package com.vabanque.room;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

/**
 * Threads shared by all room actors: a virtual-thread executor behind the per-room mailboxes and
 * one scheduler thread for game timers (timers only enqueue work into the room's mailbox).
 */
@Component
public class RoomRuntime {

    private final ExecutorService mailboxExecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final ScheduledExecutorService timers = Executors.newSingleThreadScheduledExecutor(
            Thread.ofPlatform().name("room-timers").daemon().factory());

    ExecutorService mailboxExecutor() {
        return mailboxExecutor;
    }

    ScheduledExecutorService timers() {
        return timers;
    }

    @PreDestroy
    void shutdown() {
        timers.shutdownNow();
        mailboxExecutor.shutdown();
    }
}

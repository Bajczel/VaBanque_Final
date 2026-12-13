package com.vabanque.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * Side effects requested by one engine call. The room actor executes them after the call:
 * replies to the caller, room events, timers and an explicit host-state push.
 */
public final class Effects {

    public record Reply(String type, Object payload) {
    }

    public record Event(String type, Object payload) {
    }

    public record Timer(double atMs, TimerKey key) {
    }

    private final List<Reply> replies = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();
    private final List<Timer> timers = new ArrayList<>();
    private boolean hostStateRequested;

    public void reply(String type, Object payload) {
        replies.add(new Reply(type, payload));
    }

    public void event(String type, Object payload) {
        events.add(new Event(type, payload));
    }

    public void schedule(double atMs, TimerKey key) {
        timers.add(new Timer(atMs, key));
    }

    /** Send the host projection even if the state version did not change (e.g. after HOST_ATTACH). */
    public void requestHostState() {
        hostStateRequested = true;
    }

    public List<Reply> replies() {
        return replies;
    }

    public List<Event> events() {
        return events;
    }

    public List<Timer> timers() {
        return timers;
    }

    public boolean hostStateRequested() {
        return hostStateRequested;
    }
}

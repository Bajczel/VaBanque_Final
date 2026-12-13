package com.vabanque.engine;

@FunctionalInterface
public interface ClockLookup {

    /** Clock profile of a WebSocket session; {@link ClockProfile#NONE} if unknown. */
    ClockProfile profile(String sessionId);
}

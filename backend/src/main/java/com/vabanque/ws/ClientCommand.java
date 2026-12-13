package com.vabanque.ws;

/**
 * Envelope of every client → server room command.
 *
 * @param cmdId client-generated UUID, echoed back as {@code inReplyTo}
 */
public record ClientCommand<T>(String cmdId, T payload) {
}

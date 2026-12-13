import { useEffect, useRef } from 'react';
import { Destinations, type ServerMessage } from '../realtime/protocol';
import { useGameSocket } from '../realtime/useGameSocket';

/** Transient room events (FALSE_START, BUZZ_WINNER, ANSWER_RESULT…) for toasts and sounds. */
export function useRoomEvents(roomId: string, onEvent: (event: ServerMessage) => void) {
  const { subscribe } = useGameSocket();
  const handler = useRef(onEvent);
  handler.current = onEvent;

  useEffect(
    () => subscribe<ServerMessage>(Destinations.eventsTopic(roomId), (event) => handler.current(event)),
    [roomId, subscribe],
  );
}

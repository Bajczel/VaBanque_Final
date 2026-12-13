import { useCallback, useEffect, useState } from 'react';
import { CommandError, Destinations, MessageType, type RoomSnapshot, type ServerMessage } from '../realtime/protocol';
import { useGameSocket } from '../realtime/useGameSocket';

interface Options {
  /** Host mode: attach with the host key and follow the host projection (with answers). */
  hostKey?: string;
}

/**
 * Live room state. Player/public mode: /topic/room/{roomId} + REQUEST_SNAPSHOT. Host mode:
 * /user/queue/host + HOST_ATTACH. The sync request runs on every new connection; snapshots with a
 * stateVersion lower than or equal to the current one are ignored (out-of-order broadcasts).
 */
export function useRoomState(roomId: string, { hostKey }: Options = {}) {
  const { status, connectionId, subscribe, request } = useGameSocket();
  const [room, setRoom] = useState<RoomSnapshot | null>(null);
  const [error, setError] = useState<CommandError | null>(null);

  const isHost = hostKey !== undefined;
  const destination = isHost ? Destinations.hostQueue : Destinations.roomTopic(roomId);
  const messageType = isHost ? MessageType.HOST_STATE : MessageType.STATE_UPDATE;

  const apply = useCallback((snapshot: RoomSnapshot) => {
    setRoom((current) => (current && current.stateVersion >= snapshot.stateVersion ? current : snapshot));
  }, []);

  useEffect(
    () =>
      subscribe<ServerMessage<RoomSnapshot>>(destination, (message) => {
        if (message.type === messageType && message.payload.roomId === roomId) {
          apply(message.payload);
        }
      }),
    [destination, messageType, roomId, subscribe, apply],
  );

  useEffect(() => {
    if (status !== 'ready') {
      return;
    }
    let cancelled = false;
    const sync = isHost
      ? request<RoomSnapshot>(Destinations.hostAttach(roomId), { hostKey }, { expectType: MessageType.HOST_STATE })
      : request<RoomSnapshot>(Destinations.snapshot(roomId), {}, { expectType: MessageType.STATE_UPDATE });
    sync
      .then((message) => {
        if (!cancelled) {
          setError(null);
          apply(message.payload);
        }
      })
      .catch((e: CommandError) => {
        if (!cancelled) {
          setError(e);
        }
      });
    return () => {
      cancelled = true;
    };
    // connectionId: re-sync after every reconnect.
  }, [roomId, isHost, hostKey, status, connectionId, request, apply]);

  return { room, error };
}

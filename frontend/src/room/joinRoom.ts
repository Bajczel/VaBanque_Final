import type { GameSocket } from '../realtime/GameSocket';
import { Destinations, type JoinAccepted, MessageType } from '../realtime/protocol';

/**
 * JOIN_ROOM; with a rejoinToken it re-attaches an existing seat (works during a game).
 * Rejects with CommandError (ROOM_FULL, NICK_TAKEN, GAME_ALREADY_STARTED…).
 */
export async function joinRoom(
  request: GameSocket['request'],
  roomId: string,
  nickname: string,
  rejoinToken?: string,
): Promise<JoinAccepted> {
  const reply = await request<JoinAccepted>(
    Destinations.join(roomId),
    { nickname, rejoinToken },
    { expectType: MessageType.JOIN_ACCEPTED },
  );
  return reply.payload;
}

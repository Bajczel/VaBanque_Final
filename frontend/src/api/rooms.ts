import { apiFetch } from './http';

export interface CreatedRoom {
  roomId: string;
  /** Secret for host-only commands until host accounts arrive. */
  hostKey: string;
  maxPlayers: number;
}

/** New game with the given board (a copy: later edits in the editor do not affect it). */
export const createRoom = (boardId: string) =>
  apiFetch<CreatedRoom>('/api/rooms', { method: 'POST', body: JSON.stringify({ boardId }) });

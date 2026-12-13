// Per-tab identity in sessionStorage: survives a page refresh, not shared between tabs
// (so one browser can act as host in one tab and as a player in another).

export interface HostSession {
  role: 'host';
  roomId: string;
  hostKey: string;
}

export interface PlayerSession {
  role: 'player';
  roomId: string;
  nickname: string;
  playerId: string;
  /** Lets the player take the seat back on reconnect, also during a game. */
  rejoinToken: string;
}

type StoredSession = HostSession | PlayerSession;

const KEY = 'vabanque.session';

export function saveSession(session: StoredSession): void {
  try {
    sessionStorage.setItem(KEY, JSON.stringify(session));
  } catch {
    // Storage blocked (private mode etc.): the session just won't survive a refresh.
  }
}

export function loadHostSession(roomId: string): HostSession | null {
  const session = load();
  return session?.role === 'host' && session.roomId === roomId ? session : null;
}

export function loadPlayerSession(roomId: string): PlayerSession | null {
  const session = load();
  return session?.role === 'player' && session.roomId === roomId ? session : null;
}

export function clearSession(): void {
  try {
    sessionStorage.removeItem(KEY);
  } catch {
    // ignore
  }
}

function load(): StoredSession | null {
  try {
    const raw = sessionStorage.getItem(KEY);
    return raw ? (JSON.parse(raw) as StoredSession) : null;
  } catch {
    return null;
  }
}

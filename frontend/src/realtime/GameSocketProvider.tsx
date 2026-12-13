import { createContext, type ReactNode, useEffect, useState } from 'react';
import { GameSocket } from './GameSocket';

const WS_URL = import.meta.env.VITE_WS_URL ?? '/ws-game';

export const GameSocketContext = createContext<GameSocket | null>(null);

/** Owns the single STOMP connection of the app. Use {@link useGameSocket} to access it. */
export function GameSocketProvider({ children }: { children: ReactNode }) {
  const [socket] = useState(() => new GameSocket(WS_URL));

  useEffect(() => {
    socket.start();
    return () => socket.stop();
  }, [socket]);

  return <GameSocketContext.Provider value={socket}>{children}</GameSocketContext.Provider>;
}

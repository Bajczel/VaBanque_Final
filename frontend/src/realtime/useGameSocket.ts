import { useContext, useSyncExternalStore } from 'react';
import { GameSocketContext } from './GameSocketProvider';

/**
 * Connection state (status, connectionId, clock estimate) plus the stable messaging API:
 * subscribe, publish, sendCommand, request, serverNow, toClientTime.
 */
export function useGameSocket() {
  const socket = useContext(GameSocketContext);
  if (!socket) {
    throw new Error('useGameSocket must be used inside <GameSocketProvider>');
  }
  const state = useSyncExternalStore(socket.onStateChange, socket.getState);
  return {
    ...state,
    subscribe: socket.subscribe,
    publish: socket.publish,
    sendCommand: socket.sendCommand,
    request: socket.request,
    serverNow: socket.serverNow,
    toClientTime: socket.toClientTime,
  };
}

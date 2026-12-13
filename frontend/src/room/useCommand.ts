import { useCallback, useState } from 'react';
import { CommandError } from '../realtime/protocol';
import { useGameSocket } from '../realtime/useGameSocket';

/**
 * Runs a room command and waits for the state message it causes (`expectType`: HOST_STATE for the
 * host, STATE_UPDATE for players) or an ERROR. `busy` disables the controls meanwhile, so a double
 * click cannot e.g. judge the same answer twice.
 */
export function useCommand(expectType: string) {
  const { request } = useGameSocket();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const run = useCallback(
    async (destination: string, payload: unknown = {}) => {
      setBusy(true);
      setError(null);
      try {
        await request(destination, payload, { expectType });
      } catch (e) {
        setError(e instanceof CommandError ? e.message : 'Nie udało się wykonać akcji.');
      } finally {
        setBusy(false);
      }
    },
    [request, expectType],
  );

  return { run, busy, error };
}

import { useEffect, useState } from 'react';
import { clientNow } from './clock';

/**
 * True once the local clock reaches `localTs`. Uses a precise timeout (re-armed if it fires early),
 * not a polling interval: the buzzer must light up exactly at the scheduled instant.
 */
export function useReachedAt(localTs: number | null): boolean {
  const [reached, setReached] = useState(() => localTs !== null && clientNow() >= localTs);

  useEffect(() => {
    if (localTs === null) {
      setReached(false);
      return;
    }
    let timer: ReturnType<typeof setTimeout>;
    const check = () => {
      const remaining = localTs - clientNow();
      if (remaining <= 0) {
        setReached(true);
      } else {
        setReached(false);
        timer = setTimeout(check, remaining);
      }
    };
    check();
    return () => clearTimeout(timer);
  }, [localTs]);

  return reached;
}

/** Re-renders every `intervalMs` while `active`; returns the current local time. For countdown labels only. */
export function useTicker(active: boolean, intervalMs = 100): number {
  const [now, setNow] = useState(clientNow);

  useEffect(() => {
    if (!active) return;
    setNow(clientNow());
    const id = setInterval(() => setNow(clientNow()), intervalMs);
    return () => clearInterval(id);
  }, [active, intervalMs]);

  return now;
}

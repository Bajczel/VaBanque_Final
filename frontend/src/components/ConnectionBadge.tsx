import type { ConnectionStatus } from '../realtime/GameSocket';
import { useGameSocket } from '../realtime/useGameSocket';

const LABELS: Record<ConnectionStatus, string> = {
  connecting: 'Łączenie…',
  syncing: 'Synchronizacja zegara…',
  ready: 'Połączono',
  reconnecting: 'Ponowne łączenie…',
  disconnected: 'Rozłączono',
};

const DOT: Record<ConnectionStatus, string> = {
  connecting: 'bg-amber-400',
  syncing: 'bg-amber-400',
  ready: 'bg-emerald-500',
  reconnecting: 'bg-amber-400 animate-pulse',
  disconnected: 'bg-rose-500',
};

export default function ConnectionBadge() {
  const { status, clock } = useGameSocket();
  const title = clock
    ? `offset ${clock.offsetMs.toFixed(1)} ms · RTT ${clock.rttMs.toFixed(1)} ms · jitter ${clock.jitterMs.toFixed(1)} ms · próbek ${clock.samples}`
    : undefined;

  return (
    <span
      className="inline-flex items-center gap-2 rounded-full bg-slate-100 px-3 py-1 text-xs font-medium text-slate-600"
      title={title}
    >
      <span className={`h-2 w-2 rounded-full ${DOT[status]}`} />
      {LABELS[status]}
      {status === 'ready' && clock && <span className="text-slate-400">· {Math.round(clock.rttMs)} ms</span>}
    </span>
  );
}

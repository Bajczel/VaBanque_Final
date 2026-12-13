import { useGameSocket } from '../realtime/useGameSocket';
import { useTicker } from '../realtime/timing';

interface Props {
  /** Server time of the deadline. */
  until: number | null;
  label?: string;
  className?: string;
}

/** Seconds left until a server-time deadline. */
export default function Countdown({ until, label, className = 'text-slate-500' }: Props) {
  const { toClientTime } = useGameSocket();
  const localUntil = until === null ? null : toClientTime(until);
  const now = useTicker(localUntil !== null);
  if (localUntil === null) return null;

  const remaining = Math.max(0, localUntil - now);
  return (
    <div className={`flex items-center gap-3 text-sm ${className}`}>
      {label && <span>{label}</span>}
      <span className="font-mono tabular-nums">{(remaining / 1000).toFixed(1)} s</span>
    </div>
  );
}

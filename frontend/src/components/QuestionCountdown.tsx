import { useTicker } from '../realtime/timing';

/** Big "3, 2, 1" before the question appears. `until` is a local-clock instant. */
export default function QuestionCountdown({ until, small = false }: { until: number; small?: boolean }) {
  const now = useTicker(true, 50);
  const seconds = Math.max(1, Math.ceil((until - now) / 1000));

  return (
    <div className="flex flex-col items-center gap-2 py-4" aria-live="assertive">
      <p className="text-sm font-medium uppercase tracking-wider text-slate-500">Pytanie za</p>
      <p
        key={seconds}
        className={`animate-pulse font-extrabold tabular-nums text-indigo-700 ${small ? 'text-6xl' : 'text-8xl sm:text-9xl'}`}
      >
        {seconds}
      </p>
    </div>
  );
}

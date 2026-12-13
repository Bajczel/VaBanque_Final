import type { ClockProfile, Participant } from '../realtime/protocol';

interface Props {
  players: Participant[];
  chooserId?: string | null;
  answeringId?: string | null;
  selfId?: string;
  /** Host view: shows each player's ping. */
  clocks?: Record<string, ClockProfile> | null;
  /** Current server time, to show active false-start locks. */
  serverNow: number;
}

export default function Scoreboard({ players, chooserId, answeringId, selfId, clocks, serverNow }: Props) {
  return (
    <ul className="grid grid-cols-2 gap-2 sm:grid-cols-4">
      {players.map((p) => {
        const answering = p.id === answeringId;
        const locked = p.lockedUntil !== null && p.lockedUntil > serverNow;
        const clock = clocks?.[p.id];
        return (
          <li
            key={p.id}
            className={`rounded-xl px-3 py-2.5 ring-1 transition-colors ${
              answering ? 'bg-indigo-600 text-white ring-indigo-600' : 'bg-white ring-slate-200'
            } ${p.connected ? '' : 'opacity-50'}`}
          >
            <div className="flex items-center gap-1.5 text-sm font-medium">
              <span className="truncate">{p.nickname}</span>
              {p.id === selfId && <span className="text-xs opacity-70">(Ty)</span>}
              {p.id === chooserId && (
                <span title="Wybiera pytanie" className="text-amber-500">
                  ★
                </span>
              )}
              {locked && (
                <span title="Blokada po falstarcie" className="ml-auto text-xs font-semibold text-rose-500">
                  blokada
                </span>
              )}
            </div>
            <div className={`text-2xl font-bold tabular-nums ${p.score < 0 && !answering ? 'text-rose-600' : ''}`}>
              {p.score}
            </div>
            {clocks && (
              // Host state is pushed on game changes only, so the ping may lag a few seconds behind.
              <div className={`h-4 text-xs tabular-nums ${answering ? 'text-indigo-100' : 'text-slate-400'}`}>
                {!p.connected ? 'rozłączony' : clock && clock.samples > 0 ? `ping ${Math.round(clock.rttMs)} ms` : ''}
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}

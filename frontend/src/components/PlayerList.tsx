import type { Participant } from '../realtime/protocol';

interface Props {
  players: Participant[];
  maxPlayers: number;
  /** Highlights the current player ("Ty"). */
  selfId?: string;
}

export default function PlayerList({ players, maxPlayers, selfId }: Props) {
  const emptySlots = Math.max(0, maxPlayers - players.length);

  return (
    <ul className="grid gap-2 sm:grid-cols-2">
      {players.map((player, index) => (
        <li
          key={player.id}
          className="flex items-center gap-3 rounded-lg bg-white px-4 py-3 shadow-sm ring-1 ring-slate-200"
        >
          <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full bg-indigo-100 text-sm font-bold text-indigo-700">
            {index + 1}
          </span>
          <span className="min-w-0 flex-1 truncate font-medium">{player.nickname}</span>
          {player.id === selfId && (
            <span className="rounded bg-indigo-50 px-2 py-0.5 text-xs font-semibold text-indigo-700">Ty</span>
          )}
          <span
            className={`h-2.5 w-2.5 shrink-0 rounded-full ${player.connected ? 'bg-emerald-500' : 'bg-slate-300'}`}
            title={player.connected ? 'Połączony' : 'Rozłączony'}
          />
        </li>
      ))}
      {Array.from({ length: emptySlots }, (_, i) => (
        <li
          key={`empty-${i}`}
          className="flex items-center rounded-lg border border-dashed border-slate-300 px-4 py-3 text-sm text-slate-400"
        >
          Wolne miejsce
        </li>
      ))}
    </ul>
  );
}

import type { FinalEntryView, GamePhase, Participant, RoomSnapshot } from '../realtime/protocol';
import Countdown from './Countdown';

interface Props {
  room: RoomSnapshot;
  selfId?: string;
}

/** Final status shared by the host and players: category, question, finalists and their (revealed) results. */
export default function FinalBoard({ room, selfId }: Props) {
  const fin = room.finalRound;
  if (!fin) return null;
  const name = (id: string) => room.players.find((p: Participant) => p.id === id)?.nickname ?? '?';

  return (
    <section className="space-y-5 rounded-2xl bg-indigo-950 p-6 text-white shadow-lg sm:p-8">
      <div className="flex items-baseline justify-between gap-4">
        <p className="text-sm font-semibold uppercase tracking-widest text-amber-300">Finał</p>
        <Countdown until={fin.deadline} className="text-indigo-200" />
      </div>
      <div className="text-center">
        <p className="text-xs uppercase tracking-wider text-indigo-300">Kategoria</p>
        <p className="text-2xl font-bold sm:text-3xl">{fin.categoryTitle}</p>
      </div>
      {fin.prompt && <p className="text-center text-xl font-semibold leading-snug sm:text-3xl">{fin.prompt}</p>}
      {fin.answer && (
        <p className="text-center text-indigo-200">
          Poprawna odpowiedź: <span className="font-semibold text-emerald-300">{fin.answer}</span>
        </p>
      )}
      <ul className="space-y-2">
        {fin.entries.map((e) => (
          <li
            key={e.playerId}
            className="flex items-center justify-between gap-3 rounded-lg bg-indigo-900/70 px-4 py-2.5 text-sm"
          >
            <span className="font-semibold">
              {name(e.playerId)}
              {e.playerId === selfId && <span className="ml-1 text-xs font-normal text-indigo-300">(Ty)</span>}
            </span>
            <EntryStatus entry={e} phase={room.phase} />
          </li>
        ))}
      </ul>
    </section>
  );
}

function EntryStatus({ entry: e, phase }: { entry: FinalEntryView; phase: GamePhase }) {
  if (e.revealed) {
    return (
      <span className="flex min-w-0 items-center gap-3">
        <span className="min-w-0 truncate text-indigo-200">
          {e.answer !== null ? `„${e.answer}”` : <span className="italic">brak odpowiedzi</span>}
        </span>
        <span className={`shrink-0 font-bold tabular-nums ${e.correct ? 'text-emerald-300' : 'text-rose-300'}`}>
          {e.correct ? '✓' : '✗'} {e.scoreDelta! >= 0 ? `+${e.scoreDelta}` : e.scoreDelta}
        </span>
      </span>
    );
  }
  const done = phase === 'FINAL_WAGER' ? e.wagered : phase === 'FINAL_ANSWERING' ? e.answered : true;
  const label =
    phase === 'FINAL_WAGER'
      ? e.wagered ? 'zakład przyjęty' : 'obstawia…'
      : phase === 'FINAL_ANSWERING'
        ? e.answered ? 'odpowiedź wysłana' : 'odpowiada…'
        : 'czeka na odsłonięcie';
  return <span className={done ? 'text-indigo-200' : 'animate-pulse text-amber-300'}>{label}</span>;
}

import { Link } from 'react-router-dom';
import Button from './Button';
import type { RoomSnapshot } from '../realtime/protocol';

interface Props {
  room: RoomSnapshot;
  busy?: boolean;
  /** Host only: CONTINUE to the next round / final results. */
  onContinue?: () => void;
}

/** End of a round (ROUND_END) or of the game (GAME_OVER): standings. */
export default function RoundSummary({ room, busy, onContinue }: Props) {
  const standings = [...room.players].sort((a, b) => b.score - a.score);
  const gameOver = room.phase === 'GAME_OVER';
  const hasNextRound = room.round !== null && room.round.index + 1 < room.round.count;
  // The final is played only by players with a positive score.
  const finalNext = room.hasFinal && room.players.some((p) => p.score > 0);
  const continueLabel = hasNextRound
    ? `Rozpocznij rundę ${(room.round?.index ?? 0) + 2}`
    : finalNext
      ? 'Przejdź do finału'
      : 'Pokaż wyniki końcowe';

  return (
    <section className="mx-auto max-w-md space-y-6 rounded-2xl bg-white p-8 text-center shadow-sm ring-1 ring-slate-200">
      <h2 className="text-2xl font-bold">
        {gameOver ? `Wygrywa ${standings[0]?.nickname ?? '—'}!` : `Koniec rundy ${(room.round?.index ?? 0) + 1}`}
      </h2>
      <ol className="space-y-2 text-left">
        {standings.map((p, i) => (
          <li key={p.id} className="flex items-center justify-between rounded-lg bg-slate-50 px-4 py-2">
            <span className="font-medium">
              {i + 1}. {p.nickname}
            </span>
            <span className={`font-bold tabular-nums ${p.score < 0 ? 'text-rose-600' : ''}`}>{p.score}</span>
          </li>
        ))}
      </ol>
      {onContinue && !gameOver && (
        <Button onClick={onContinue} busy={busy}>
          {continueLabel}
        </Button>
      )}
      {gameOver && (
        <Link to="/" className="block text-sm font-medium text-indigo-700 hover:underline">
          Wróć na stronę główną
        </Link>
      )}
    </section>
  );
}

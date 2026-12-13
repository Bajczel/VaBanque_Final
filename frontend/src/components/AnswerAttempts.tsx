import type { AnswerAttempt, Participant } from '../realtime/protocol';

/** Answers given to the current question: "Ania: „Odra” ✗". */
export default function AnswerAttempts({ attempts, players }: { attempts: AnswerAttempt[]; players: Participant[] }) {
  if (attempts.length === 0) return null;
  const name = (id: string) => players.find((p) => p.id === id)?.nickname ?? '?';

  return (
    <ul className="space-y-1 text-sm">
      {attempts.map((a, i) => (
        <li
          key={i}
          className={`flex items-center justify-between gap-3 rounded-lg px-3 py-1.5 ${
            a.correct ? 'bg-emerald-50 text-emerald-800' : 'bg-rose-50 text-rose-800'
          }`}
        >
          <span className="min-w-0 truncate">
            <span className="font-semibold">{name(a.playerId)}:</span>{' '}
            {a.text !== null ? `„${a.text}”` : <span className="italic opacity-75">brak odpowiedzi / ocena gospodarza</span>}
          </span>
          <span aria-label={a.correct ? 'dobrze' : 'źle'} className="font-bold">
            {a.correct ? '✓' : '✗'}
          </span>
        </li>
      ))}
    </ul>
  );
}

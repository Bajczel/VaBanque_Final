import AnswerAttempts from '../../components/AnswerAttempts';
import Button from '../../components/Button';
import Countdown from '../../components/Countdown';
import QuestionCountdown from '../../components/QuestionCountdown';
import { Destinations, type QuestionView, type RoomSnapshot } from '../../realtime/protocol';
import { useQuestionReveal } from '../../room/useQuestionReveal';

interface Props {
  room: RoomSnapshot;
  question: QuestionView;
  busy: boolean;
  run: (destination: string, payload?: unknown) => void;
}

export default function QuestionPanel({ room, question: q, busy, run }: Props) {
  // The host screen may be shown to everybody, so it also hides the question during the countdown.
  const { visible, counting, opensLocal } = useQuestionReveal(q);
  const name = (id: string | null) => room.players.find((p) => p.id === id)?.nickname ?? '?';
  const roomId = room.roomId;
  const chooser = room.players.find((p) => p.id === room.chooserPlayerId);

  return (
    <section className="space-y-6 rounded-2xl bg-white p-6 shadow-sm ring-1 ring-slate-200 sm:p-8">
      <div className="flex items-baseline justify-between gap-4">
        <p className="text-sm font-semibold uppercase tracking-wider text-indigo-700">{q.categoryTitle}</p>
        <p className="text-2xl font-bold text-amber-500">{q.value}</p>
      </div>

      {counting && opensLocal !== null && (
        <>
          {chooser && <p className="text-center text-sm text-slate-500">{chooser.nickname} wybiera to pytanie</p>}
          <QuestionCountdown until={opensLocal} />
        </>
      )}

      {visible && <p className="text-center text-2xl font-semibold leading-snug sm:text-4xl">{q.prompt}</p>}

      {visible && q.answer && (
        <p className="rounded-lg bg-emerald-50 px-4 py-2 text-center text-emerald-800 ring-1 ring-emerald-200">
          <span className="text-xs uppercase tracking-wider">Odpowiedź</span>
          <br />
          <span className="text-lg font-semibold">{q.answer}</span>
        </p>
      )}

      <div className="mx-auto max-w-md">
        <AnswerAttempts attempts={q.attempts} players={room.players} />
      </div>

      <div className="mx-auto max-w-md space-y-3">
        {room.phase === 'BUZZER_OPEN' && visible && (
          <>
            <p className="text-center text-lg font-semibold">Czekam na zgłoszenia…</p>
            <div className="flex justify-center">
              <Countdown until={q.closesAt} label="Pozostało" />
            </div>
            <Button variant="secondary" onClick={() => run(Destinations.reveal(roomId))} disabled={busy}>
              Nikt nie wie — pokaż odpowiedź
            </Button>
          </>
        )}

        {room.phase === 'BUZZER_ARBITRATION' && (
          <p className="text-center text-lg font-semibold">Rozstrzyganie zgłoszeń…</p>
        )}

        {room.phase === 'ANSWERING' && q.answeringPlayerId && (
          <>
            <div className="text-center">
              <p className="text-sm text-slate-500">Odpowiada</p>
              <p className="text-3xl font-bold text-indigo-700">{name(q.answeringPlayerId)}</p>
              <p className="mt-1 animate-pulse text-sm text-slate-500">wpisuje odpowiedź…</p>
            </div>
            <ol className="space-y-1 text-sm">
              {q.ranking.map((r, i) => (
                <li key={r.playerId} className="flex justify-between rounded bg-slate-50 px-3 py-1">
                  <span>
                    {i + 1}. {name(r.playerId)}
                  </span>
                  <span className="font-mono tabular-nums text-slate-500">{Math.round(r.reactionMs)} ms</span>
                </li>
              ))}
            </ol>
            <div className="flex justify-center">
              <Countdown until={q.answerDeadline} label="Czas na odpowiedź" />
            </div>
            <p className="pt-2 text-center text-xs text-slate-400">
              Odpowiedź sprawdza się automatycznie. Ocena ręczna (np. gdy gracz nie może pisać):
            </p>
            <div className="grid grid-cols-2 gap-3">
              <Button
                onClick={() =>
                  run(Destinations.answerResult(roomId), {
                    questionId: q.questionId,
                    playerId: q.answeringPlayerId,
                    correct: true,
                  })
                }
                disabled={busy}
                variant="success"
              >
                Dobrze +{q.value}
              </Button>
              <Button
                onClick={() =>
                  run(Destinations.answerResult(roomId), {
                    questionId: q.questionId,
                    playerId: q.answeringPlayerId,
                    correct: false,
                  })
                }
                disabled={busy}
                variant="danger"
              >
                Źle −{q.value}
              </Button>
            </div>
          </>
        )}

        {room.phase === 'QUESTION_REVEAL' && (
          <Button onClick={() => run(Destinations.continue(roomId))} busy={busy}>
            Dalej
          </Button>
        )}
      </div>
    </section>
  );
}

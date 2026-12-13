import AnswerAttempts from '../../components/AnswerAttempts';
import BoardGrid from '../../components/BoardGrid';
import ErrorBanner from '../../components/ErrorBanner';
import EventToast from '../../components/EventToast';
import QuestionCountdown from '../../components/QuestionCountdown';
import RoundSummary from '../../components/RoundSummary';
import Scoreboard from '../../components/Scoreboard';
import { Destinations, MessageType, type RoomSnapshot } from '../../realtime/protocol';
import { useGameSocket } from '../../realtime/useGameSocket';
import { useCommand } from '../../room/useCommand';
import { useEventFeed } from '../../room/useEventFeed';
import { useQuestionReveal } from '../../room/useQuestionReveal';
import FinalBoard from '../../components/FinalBoard';
import { FINAL_PHASES, ROUND_NAMES } from '../host/HostGame';
import FinalPlayerPanel from './FinalPlayerPanel';
import AnswerForm from './AnswerForm';
import Buzzer from './Buzzer';

export default function PlayerGame({ room, playerId }: { room: RoomSnapshot; playerId: string }) {
  const { serverNow } = useGameSocket();
  const { run, busy, error } = useCommand(MessageType.STATE_UPDATE);
  const feed = useEventFeed(room.roomId, room.players);
  const q = room.activeQuestion;
  const { visible, counting, opensLocal } = useQuestionReveal(q);
  const chooser = room.players.find((p) => p.id === room.chooserPlayerId);
  const myTurn = room.chooserPlayerId === playerId;

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Scoreboard
        players={room.players}
        selfId={playerId}
        chooserId={room.chooserPlayerId}
        answeringId={q?.answeringPlayerId}
        serverNow={serverNow()}
      />

      {error && <ErrorBanner>{error}</ErrorBanner>}

      {room.phase === 'BOARD' && room.round && (
        <section className="space-y-3">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="text-lg font-semibold">{ROUND_NAMES[room.round.type]}</h2>
            <p className={`text-sm ${myTurn ? 'font-semibold text-indigo-700' : 'text-slate-500'}`}>
              {myTurn ? 'Twój wybór — kliknij pytanie' : `Wybiera ${chooser?.nickname ?? '…'}`}
            </p>
          </div>
          <BoardGrid
            round={room.round}
            disabled={busy}
            onSelect={myTurn ? (questionId) => run(Destinations.select(room.roomId), { questionId }) : undefined}
          />
        </section>
      )}

      {q && (
        <div className="mx-auto max-w-lg space-y-6">
          <section className="space-y-2 rounded-2xl bg-white px-6 py-5 text-center shadow-sm ring-1 ring-slate-200">
            <p className="text-xs font-semibold uppercase tracking-wider text-indigo-700">
              {q.categoryTitle} · {q.value}
            </p>
            {counting && opensLocal !== null && <QuestionCountdown until={opensLocal} small />}
            {visible &&
              (q.prompt !== null ? (
                <p className="text-lg font-medium leading-snug">{q.prompt}</p>
              ) : (
                <p className="text-sm text-slate-400">Wczytywanie pytania…</p>
              ))}
            {visible && q.answer && (
              <p className="text-sm text-emerald-700">
                Odpowiedź: <span className="font-semibold">{q.answer}</span>
              </p>
            )}
            <AnswerAttempts attempts={q.attempts} players={room.players} />
          </section>
          {room.phase === 'ANSWERING' && q.answeringPlayerId === playerId ? (
            <AnswerForm
              key={`${q.questionId}-${q.armId}`}
              roomId={room.roomId}
              questionId={q.questionId}
              deadline={q.answerDeadline}
            />
          ) : (
            <Buzzer room={room} playerId={playerId} />
          )}
        </div>
      )}

      {FINAL_PHASES.has(room.phase) && (
        <div className="mx-auto max-w-lg space-y-4">
          <FinalBoard room={room} selfId={playerId} />
          <FinalPlayerPanel room={room} playerId={playerId} />
        </div>
      )}

      {(room.phase === 'ROUND_END' || room.phase === 'GAME_OVER') && <RoundSummary room={room} />}

      {room.phase === 'GAME_OVER' && (
        <div className="mx-auto max-w-lg">
          <FinalBoard room={room} selfId={playerId} />
        </div>
      )}

      <EventToast item={feed} />
    </div>
  );
}

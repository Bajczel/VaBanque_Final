import BoardGrid from '../../components/BoardGrid';
import ErrorBanner from '../../components/ErrorBanner';
import EventToast from '../../components/EventToast';
import RoundSummary from '../../components/RoundSummary';
import Scoreboard from '../../components/Scoreboard';
import { Destinations, type GamePhase, MessageType, type RoomSnapshot } from '../../realtime/protocol';
import { useGameSocket } from '../../realtime/useGameSocket';
import { useCommand } from '../../room/useCommand';
import { useEventFeed } from '../../room/useEventFeed';
import FinalBoard from '../../components/FinalBoard';
import FinalHostPanel from './FinalHostPanel';
import QuestionPanel from './QuestionPanel';

export const ROUND_NAMES = { SINGLE: 'Runda 1', DOUBLE: 'Runda 2 — podwójne stawki', FINAL: 'Finał' } as const;
export const FINAL_PHASES = new Set<GamePhase>(['FINAL_WAGER', 'FINAL_ANSWERING', 'FINAL_REVEAL']);

export default function HostGame({ room }: { room: RoomSnapshot }) {
  const { serverNow } = useGameSocket();
  const { run, busy, error } = useCommand(MessageType.HOST_STATE);
  const feed = useEventFeed(room.roomId, room.players);
  const chooser = room.players.find((p) => p.id === room.chooserPlayerId);
  // Players pick; the host stands in only while the chooser is disconnected.
  const hostMayPick = chooser !== undefined && !chooser.connected;

  return (
    <div className="space-y-6">
      <Scoreboard
        players={room.players}
        chooserId={room.chooserPlayerId}
        answeringId={room.activeQuestion?.answeringPlayerId}
        clocks={room.playerClocks}
        serverNow={serverNow()}
      />

      {error && <ErrorBanner>{error}</ErrorBanner>}

      {room.phase === 'BOARD' && room.round && (
        <section className="space-y-3">
          <div className="flex flex-wrap items-baseline justify-between gap-2">
            <h2 className="text-lg font-semibold">{ROUND_NAMES[room.round.type]}</h2>
            {chooser && (
              <p className="text-sm text-slate-500">
                Wybiera: <span className="font-semibold text-slate-800">{chooser.nickname}</span>
              </p>
            )}
          </div>
          {hostMayPick && (
            <p className="rounded-lg bg-amber-50 px-4 py-2 text-sm text-amber-800 ring-1 ring-amber-200">
              {chooser.nickname} jest rozłączony — możesz wybrać pytanie za niego.
            </p>
          )}
          <BoardGrid
            round={room.round}
            disabled={busy}
            onSelect={hostMayPick ? (questionId) => run(Destinations.select(room.roomId), { questionId }) : undefined}
          />
        </section>
      )}

      {room.activeQuestion && <QuestionPanel room={room} question={room.activeQuestion} busy={busy} run={run} />}

      {FINAL_PHASES.has(room.phase) && <FinalHostPanel room={room} busy={busy} run={run} />}

      {(room.phase === 'ROUND_END' || room.phase === 'GAME_OVER') && (
        <RoundSummary room={room} busy={busy} onContinue={() => run(Destinations.continue(room.roomId))} />
      )}

      {room.phase === 'GAME_OVER' && <FinalBoard room={room} />}

      <EventToast item={feed} />
    </div>
  );
}

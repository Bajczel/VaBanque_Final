import { useEffect, useRef, useState } from 'react';
import { clientNow } from '../../realtime/clock';
import { Destinations, type RoomSnapshot } from '../../realtime/protocol';
import { useReachedAt, useTicker } from '../../realtime/timing';
import { useGameSocket } from '../../realtime/useGameSocket';

type BuzzerState =
  | 'idle'
  | 'waiting' // countdown / unlock scheduled: pressing now is a false start
  | 'open'
  | 'pending'
  | 'answering'
  | 'other'
  | 'attempted'
  | 'locked'
  | 'closed';

/** Pressing sends BUZZ_IN; in 'waiting' the server punishes it as a false start (like in the TV show). */
const PRESSABLE = new Set<BuzzerState>(['waiting', 'open']);

const STYLES: Record<BuzzerState, string> = {
  idle: 'bg-slate-200 text-slate-500',
  waiting: 'bg-slate-300 text-slate-600 active:bg-slate-400',
  open: 'bg-emerald-500 text-white shadow-[0_0_60px_rgba(16,185,129,0.6)] active:bg-emerald-600',
  pending: 'bg-amber-400 text-amber-950',
  answering: 'bg-indigo-600 text-white',
  other: 'bg-slate-200 text-slate-600',
  attempted: 'bg-slate-200 text-slate-500',
  locked: 'bg-rose-500 text-white',
  closed: 'bg-slate-200 text-slate-500',
};

interface Props {
  room: RoomSnapshot;
  playerId: string;
}

export default function Buzzer({ room, playerId }: Props) {
  const { sendCommand, toClientTime } = useGameSocket();
  const [pressed, setPressed] = useState<{ questionId: string; armId: number } | null>(null);
  const q = room.activeQuestion;
  const me = room.players.find((p) => p.id === playerId);

  // Exact local instants (server time converted with the synced offset).
  const opened = useReachedAt(q?.opensAt != null ? toClientTime(q.opensAt) : null);
  const lockLocal = me?.lockedUntil != null ? toClientTime(me.lockedUntil) : null;
  const lockOver = useReachedAt(lockLocal);
  const locked = lockLocal !== null && !lockOver;
  const now = useTicker(locked);

  let state: BuzzerState;
  if (!q || !me) state = 'idle';
  else if (room.phase === 'QUESTION_REVEAL') state = 'closed';
  else if (room.phase === 'ANSWERING') state = q.answeringPlayerId === me.id ? 'answering' : 'other';
  else if (q.attemptedPlayerIds.includes(me.id)) state = 'attempted';
  else if (locked) state = 'locked';
  else if (!q.eligiblePlayerIds.includes(me.id)) state = 'attempted';
  else if (pressed?.questionId === q.questionId && pressed.armId === q.armId) state = 'pending';
  else state = opened ? 'open' : 'waiting';

  const press = () => {
    const clientPressTs = clientNow(); // first thing: the press instant is what counts
    if (!q || !PRESSABLE.has(state)) return;
    try {
      sendCommand(Destinations.buzz(room.roomId), { questionId: q.questionId, armId: q.armId, clientPressTs });
    } catch {
      return; // not connected
    }
    if (state === 'open') setPressed({ questionId: q.questionId, armId: q.armId });
    navigator.vibrate?.(30);
  };

  // Space bar as a buzzer on desktop.
  const pressRef = useRef(press);
  pressRef.current = press;
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const typing = e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement;
      if (e.code === 'Space' && !e.repeat && !typing) {
        e.preventDefault();
        pressRef.current();
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  const answeringName = room.players.find((p) => p.id === q?.answeringPlayerId)?.nickname;
  const label: Record<BuzzerState, string> = {
    idle: 'Czekaj na pytanie',
    waiting: 'Czekaj…',
    open: 'ZGŁOŚ SIĘ!',
    pending: 'Zgłoszono…',
    answering: 'Odpowiadasz!',
    other: `Odpowiada ${answeringName ?? '…'}`,
    attempted: 'Już odpowiadałeś',
    locked: `Falstart! ${lockLocal ? Math.max(0, (lockLocal - now) / 1000).toFixed(1) : ''} s`,
    closed: 'Pytanie zakończone',
  };

  return (
    <div className="flex flex-col items-center gap-3">
      <button
        type="button"
        onPointerDown={(e) => {
          e.preventDefault();
          press();
        }}
        disabled={!PRESSABLE.has(state)}
        aria-label={label[state]}
        className={`flex aspect-square w-64 max-w-[80vw] touch-manipulation select-none items-center justify-center rounded-full px-6 text-center text-2xl font-extrabold uppercase tracking-wide transition-colors duration-75 sm:w-72 ${STYLES[state]}`}
      >
        {label[state]}
      </button>
      <p className="h-5 text-xs text-slate-500">
        {state === 'waiting' && 'Naciśnięcie przed zapaleniem przycisku to falstart.'}
        {state === 'open' && 'Możesz też użyć spacji.'}
      </p>
    </div>
  );
}

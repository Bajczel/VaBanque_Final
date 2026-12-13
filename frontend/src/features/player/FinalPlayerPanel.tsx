import { type FormEvent, type ReactNode, useState } from 'react';
import Button from '../../components/Button';
import ErrorBanner from '../../components/ErrorBanner';
import { Destinations, FINAL_QUESTION_ID, MessageType, type RoomSnapshot } from '../../realtime/protocol';
import { useCommand } from '../../room/useCommand';
import AnswerForm from './AnswerForm';

/** The player's own part of the final: secret wager, then secret answer. */
export default function FinalPlayerPanel({ room, playerId }: { room: RoomSnapshot; playerId: string }) {
  const fin = room.finalRound;
  const entry = fin?.entries.find((e) => e.playerId === playerId);
  const score = room.players.find((p) => p.id === playerId)?.score ?? 0;

  if (!fin || !entry) {
    return <Info>W finale grają tylko gracze z dodatnim wynikiem — tym razem kibicujesz.</Info>;
  }
  if (room.phase === 'FINAL_WAGER') {
    return entry.wagered ? (
      <Info>Zakład przyjęty. Czekamy na pozostałych finalistów…</Info>
    ) : (
      <WagerForm roomId={room.roomId} max={score} />
    );
  }
  if (room.phase === 'FINAL_ANSWERING') {
    return entry.answered ? (
      <Info>Odpowiedź wysłana. Wyniki odsłoni gospodarz.</Info>
    ) : (
      <AnswerForm roomId={room.roomId} questionId={FINAL_QUESTION_ID} deadline={fin.deadline} title="Twoja odpowiedź" />
    );
  }
  return null;
}

function WagerForm({ roomId, max }: { roomId: string; max: number }) {
  const [amount, setAmount] = useState('');
  const { run, busy, error } = useCommand(MessageType.STATE_UPDATE);
  const value = Number(amount);
  const valid = amount !== '' && Number.isInteger(value) && value >= 0 && value <= max;

  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (valid && !busy) run(Destinations.wager(roomId), { amount: value });
  };

  return (
    <form onSubmit={submit} className="space-y-3 rounded-2xl bg-indigo-600 p-5 text-white shadow-lg">
      <p className="text-lg font-bold">Twój zakład</p>
      <p className="text-sm text-indigo-100">
        Postaw od 0 do {max}. Dobra odpowiedź dodaje zakład, zła go odejmuje. Nikt nie zobaczy zakładu przed odsłonięciem.
      </p>
      <input
        value={amount}
        onChange={(e) => setAmount(e.target.value.replace(/\D/g, ''))}
        inputMode="numeric"
        autoFocus
        placeholder="0"
        aria-label="Wysokość zakładu"
        className="block w-full rounded-lg border-0 px-3 py-3 text-center text-2xl font-bold tabular-nums text-slate-900 focus:ring-2 focus:ring-amber-300 focus:outline-none"
      />
      <div className="grid grid-cols-3 gap-2 text-sm">
        {[
          ['0', 0],
          ['Połowa', Math.floor(max / 2)],
          ['Va banque!', max],
        ].map(([label, v]) => (
          <button
            key={label}
            type="button"
            onClick={() => setAmount(String(v))}
            className="rounded-lg bg-indigo-500 px-2 py-2 font-semibold hover:bg-indigo-400"
          >
            {label}
          </button>
        ))}
      </div>
      {amount !== '' && !valid && <p className="text-sm text-amber-200">Maksymalnie {max}.</p>}
      {error && <ErrorBanner>{error}</ErrorBanner>}
      <Button type="submit" variant="secondary" disabled={!valid} busy={busy}>
        Postaw
      </Button>
    </form>
  );
}

function Info({ children }: { children: ReactNode }) {
  return (
    <p className="rounded-2xl bg-white px-6 py-5 text-center text-slate-600 shadow-sm ring-1 ring-slate-200">{children}</p>
  );
}

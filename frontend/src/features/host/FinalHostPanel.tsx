import Button from '../../components/Button';
import FinalBoard from '../../components/FinalBoard';
import { Destinations, type RoomSnapshot } from '../../realtime/protocol';

interface Props {
  room: RoomSnapshot;
  busy: boolean;
  run: (destination: string, payload?: unknown) => void;
}

/** Host view of the final: progress while finalists wager and answer, then reveals one by one. */
export default function FinalHostPanel({ room, busy, run }: Props) {
  const fin = room.finalRound;
  if (!fin) return null;
  const next = fin.entries.find((e) => !e.revealed);
  const nextName = room.players.find((p) => p.id === next?.playerId)?.nickname;

  return (
    <div className="space-y-4">
      <FinalBoard room={room} />
      <div className="mx-auto max-w-md space-y-2">
        {room.phase === 'FINAL_WAGER' && (
          <p className="text-center text-sm text-slate-500">
            Finaliści obstawiają w tajemnicy. Pytanie pojawi się, gdy wszyscy postawią albo skończy się czas.
          </p>
        )}
        {room.phase === 'FINAL_ANSWERING' && (
          <p className="text-center text-sm text-slate-500">
            Finaliści wpisują odpowiedzi. Odsłanianie zacznie się, gdy wszyscy odpowiedzą albo skończy się czas.
          </p>
        )}
        {room.phase === 'FINAL_REVEAL' && (
          <Button onClick={() => run(Destinations.continue(room.roomId))} busy={busy}>
            {next ? `Odsłoń: ${nextName ?? '…'}` : 'Pokaż wyniki końcowe'}
          </Button>
        )}
      </div>
    </div>
  );
}

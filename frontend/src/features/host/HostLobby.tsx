import Button from '../../components/Button';
import ErrorBanner from '../../components/ErrorBanner';
import PinDisplay from '../../components/PinDisplay';
import PlayerList from '../../components/PlayerList';
import { Destinations, MessageType, MIN_PLAYERS, type RoomSnapshot } from '../../realtime/protocol';
import { useGameSocket } from '../../realtime/useGameSocket';
import { useCommand } from '../../room/useCommand';

export default function HostLobby({ room }: { room: RoomSnapshot }) {
  const { status } = useGameSocket();
  const { run, busy, error } = useCommand(MessageType.HOST_STATE);
  const connectedPlayers = room.players.filter((p) => p.connected).length;
  const canStart = status === 'ready' && connectedPlayers >= MIN_PLAYERS && !busy;

  return (
    <div className="space-y-8">
      <section className="rounded-2xl bg-white px-6 py-8 shadow-sm ring-1 ring-slate-200">
        <PinDisplay pin={room.roomId} />
      </section>

      <section className="space-y-3">
        <div className="flex items-baseline justify-between">
          <h2 className="text-lg font-semibold">Gracze</h2>
          <span className="text-sm text-slate-500">
            {room.players.length} / {room.maxPlayers}
          </span>
        </div>
        <PlayerList players={room.players} maxPlayers={room.maxPlayers} />
      </section>

      <div className="mx-auto max-w-xs space-y-3">
        {error && <ErrorBanner>{error}</ErrorBanner>}
        <Button onClick={() => run(Destinations.start(room.roomId))} disabled={!canStart} busy={busy}>
          Rozpocznij grę
        </Button>
        {connectedPlayers < MIN_PLAYERS && (
          <p className="text-center text-xs text-slate-500">Potrzeba co najmniej {MIN_PLAYERS} graczy.</p>
        )}
      </div>
    </div>
  );
}

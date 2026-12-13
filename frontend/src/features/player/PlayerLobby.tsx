import PlayerList from '../../components/PlayerList';
import type { RoomSnapshot } from '../../realtime/protocol';

export default function PlayerLobby({ room, playerId }: { room: RoomSnapshot; playerId: string }) {
  return (
    <div className="mx-auto max-w-lg space-y-8">
      <section className="rounded-2xl bg-white px-6 py-10 text-center shadow-sm ring-1 ring-slate-200">
        <div className="mx-auto flex w-fit gap-1.5" aria-hidden>
          {[0, 150, 300].map((delay) => (
            <span
              key={delay}
              className="h-2.5 w-2.5 animate-bounce rounded-full bg-indigo-500"
              style={{ animationDelay: `${delay}ms` }}
            />
          ))}
        </div>
        <h1 className="mt-4 text-xl font-semibold">Oczekiwanie na rozpoczęcie gry przez gospodarza...</h1>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-semibold">W poczekalni</h2>
        <PlayerList players={room.players} maxPlayers={room.maxPlayers} selfId={playerId} />
      </section>
    </div>
  );
}

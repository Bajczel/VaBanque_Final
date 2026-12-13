import { useEffect, useMemo, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router-dom';
import ErrorBanner from '../components/ErrorBanner';
import Layout from '../components/Layout';
import PlayerGame from '../features/player/PlayerGame';
import PlayerLobby from '../features/player/PlayerLobby';
import { CommandError } from '../realtime/protocol';
import { useGameSocket } from '../realtime/useGameSocket';
import { joinRoom } from '../room/joinRoom';
import { clearSession, loadPlayerSession, type PlayerSession, saveSession } from '../room/session';
import { useRoomState } from '../room/useRoomState';

export default function PlayerPage() {
  const { roomId = '' } = useParams();
  // Memoised: the join effect below depends on the session object.
  const session = useMemo(() => loadPlayerSession(roomId), [roomId]);
  if (!session) {
    return <Navigate to={`/?pin=${encodeURIComponent(roomId)}`} replace />;
  }
  return <PlayerView session={session} />;
}

function PlayerView({ session }: { session: PlayerSession }) {
  const { roomId, nickname, rejoinToken } = session;
  const { status, connectionId, request } = useGameSocket();
  const { room } = useRoomState(roomId);
  const [playerId, setPlayerId] = useState(session.playerId);
  const [joinError, setJoinError] = useState<CommandError | null>(null);

  // The seat belongs to the WebSocket session, so (re)join on every new connection. The rejoin
  // token takes the same seat back, also during a game. On the connection used by the Home page
  // this is a no-op: the server treats a repeated join from the same session as idempotent.
  useEffect(() => {
    if (status !== 'ready') return;
    let cancelled = false;
    joinRoom(request, roomId, nickname, rejoinToken)
      .then((accepted) => {
        if (cancelled) return;
        setJoinError(null);
        setPlayerId(accepted.playerId);
        saveSession({ ...session, playerId: accepted.playerId, rejoinToken: accepted.rejoinToken });
      })
      .catch((e: CommandError) => {
        if (!cancelled) setJoinError(e);
      });
    return () => {
      cancelled = true;
    };
  }, [status, connectionId, request, roomId, nickname, rejoinToken, session]);

  if (joinError && joinError.code !== 'CONNECTION_LOST') {
    return (
      <Layout>
        <div className="mx-auto max-w-md space-y-4">
          <ErrorBanner>{joinError.message}</ErrorBanner>
          <Link
            to={`/?pin=${roomId}`}
            onClick={clearSession}
            className="block text-center text-sm font-medium text-indigo-700 hover:underline"
          >
            Wróć na stronę główną
          </Link>
        </div>
      </Layout>
    );
  }

  return (
    <Layout>
      <p className="mb-6 text-center text-sm text-slate-500">
        Pokój <span className="font-mono font-semibold text-slate-700">{roomId}</span> · grasz jako{' '}
        <span className="font-semibold text-slate-700">{nickname}</span>
      </p>
      {!room ? (
        <p className="text-center text-sm text-slate-500">Wczytywanie…</p>
      ) : room.phase === 'LOBBY' ? (
        <PlayerLobby room={room} playerId={playerId} />
      ) : (
        <PlayerGame room={room} playerId={playerId} />
      )}
    </Layout>
  );
}

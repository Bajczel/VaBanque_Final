import { Link, useParams } from 'react-router-dom';
import ErrorBanner from '../components/ErrorBanner';
import Layout from '../components/Layout';
import HostGame from '../features/host/HostGame';
import HostLobby from '../features/host/HostLobby';
import { loadHostSession } from '../room/session';
import { useRoomState } from '../room/useRoomState';

export default function HostPage() {
  const { roomId = '' } = useParams();
  const host = loadHostSession(roomId);

  if (!host) {
    return <Problem message={`Nie jesteś gospodarzem pokoju ${roomId}.`} />;
  }
  return <HostView roomId={roomId} hostKey={host.hostKey} />;
}

function HostView({ roomId, hostKey }: { roomId: string; hostKey: string }) {
  const { room, error } = useRoomState(roomId, { hostKey });

  if (error?.code === 'ROOM_NOT_FOUND') {
    return <Problem message={`Pokój ${roomId} już nie istnieje (np. po restarcie serwera).`} />;
  }
  if (error?.code === 'NOT_HOST') {
    return <Problem message={error.message} />;
  }

  return (
    <Layout>
      {!room ? (
        <p className="text-center text-sm text-slate-500">Wczytywanie…</p>
      ) : room.phase === 'LOBBY' ? (
        <HostLobby room={room} />
      ) : (
        <HostGame room={room} />
      )}
    </Layout>
  );
}

function Problem({ message }: { message: string }) {
  return (
    <Layout>
      <div className="mx-auto max-w-md space-y-4">
        <ErrorBanner>{message}</ErrorBanner>
        <Link to="/" className="block text-center text-sm font-medium text-indigo-700 hover:underline">
          Wróć na stronę główną
        </Link>
      </div>
    </Layout>
  );
}

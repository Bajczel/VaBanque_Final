import { type FormEvent, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import Button from '../components/Button';
import ErrorBanner from '../components/ErrorBanner';
import Layout from '../components/Layout';
import { CommandError } from '../realtime/protocol';
import { useGameSocket } from '../realtime/useGameSocket';
import { joinRoom } from '../room/joinRoom';
import { saveSession } from '../room/session';

const PIN_PATTERN = /^\d{6}$/;
const NICK_MAX = 20;

export default function HomePage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const { status, request } = useGameSocket();

  const [pin, setPin] = useState(params.get('pin') ?? '');
  const [nickname, setNickname] = useState('');
  const [joining, setJoining] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const connected = status === 'ready';
  const canJoin = connected && PIN_PATTERN.test(pin) && nickname.trim().length > 0 && !joining;

  const handleJoin = async (event: FormEvent) => {
    event.preventDefault();
    if (!canJoin) return;
    setJoining(true);
    setError(null);
    try {
      const trimmed = nickname.trim();
      const { playerId, rejoinToken } = await joinRoom(request, pin, trimmed);
      saveSession({ role: 'player', roomId: pin, nickname: trimmed, playerId, rejoinToken });
      navigate(`/play/${pin}`);
    } catch (e) {
      setError(messageOf(e));
      setJoining(false);
    }
  };

  return (
    <Layout>
      <div className="mx-auto max-w-md space-y-6">
        <div className="text-center">
          <h1 className="text-3xl font-bold tracking-tight">Va Banque</h1>
          <p className="mt-1 text-slate-500">Teleturniej dla 2–4 graczy</p>
        </div>

        {error && <ErrorBanner>{error}</ErrorBanner>}

        <form onSubmit={handleJoin} className="space-y-4 rounded-2xl bg-white p-6 shadow-sm ring-1 ring-slate-200">
          <h2 className="text-lg font-semibold">Dołącz do gry</h2>
          <label className="block">
            <span className="text-sm font-medium text-slate-700">Kod PIN</span>
            <input
              value={pin}
              onChange={(e) => setPin(e.target.value.replace(/\D/g, '').slice(0, 6))}
              inputMode="numeric"
              autoComplete="off"
              placeholder="000000"
              className="mt-1 block w-full rounded-lg border-0 px-3 py-3 text-center font-mono text-2xl tracking-[0.4em] ring-1 ring-slate-300 placeholder:text-slate-300 focus:ring-2 focus:ring-indigo-600 focus:outline-none"
            />
          </label>
          <label className="block">
            <span className="text-sm font-medium text-slate-700">Nick</span>
            <input
              value={nickname}
              onChange={(e) => setNickname(e.target.value.slice(0, NICK_MAX))}
              autoComplete="nickname"
              placeholder="np. Michał"
              className="mt-1 block w-full rounded-lg border-0 px-3 py-2.5 ring-1 ring-slate-300 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none"
            />
          </label>
          <Button type="submit" disabled={!canJoin} busy={joining}>
            Dołącz
          </Button>
          {!connected && <p className="text-center text-xs text-slate-500">Czekam na połączenie z serwerem…</p>}
        </form>

        <div className="flex items-center gap-3 text-xs uppercase tracking-wider text-slate-400">
          <span className="h-px flex-1 bg-slate-200" />
          lub
          <span className="h-px flex-1 bg-slate-200" />
        </div>

        {/* The game is started from the board list: the host picks a board first. */}
        <Button variant="secondary" onClick={() => navigate('/boards')}>
          Stwórz nową grę
        </Button>
      </div>
    </Layout>
  );
}

function messageOf(error: unknown): string {
  if (error instanceof CommandError) return error.message;
  return 'Coś poszło nie tak. Spróbuj ponownie.';
}

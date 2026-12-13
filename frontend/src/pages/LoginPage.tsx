import { type FormEvent, useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { ApiError } from '../api/http';
import { useAuth } from '../auth/authContext';
import ApiErrorBanner from '../components/ApiErrorBanner';
import Button from '../components/Button';
import Layout from '../components/Layout';

type Mode = 'login' | 'register';

const field =
  'mt-1 block w-full rounded-lg border-0 px-3 py-2.5 ring-1 ring-slate-300 placeholder:text-slate-400 focus:ring-2 focus:ring-indigo-600 focus:outline-none';

/** Only paths inside the app (no "//evil.example" redirects). */
function safeNext(next: string | null) {
  return next && next.startsWith('/') && !next.startsWith('//') ? next : '/boards';
}

/** Host login and registration. Players do not need an account. */
export default function LoginPage() {
  const { user, loading, login, register, registrationCodeRequired } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const next = safeNext(params.get('next'));

  const [mode, setMode] = useState<Mode>('login');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [passwordAgain, setPasswordAgain] = useState('');
  const [code, setCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<ApiError | null>(null);

  if (!loading && user) return <Navigate to={next} replace />;

  const switchMode = (m: Mode) => {
    setMode(m);
    setError(null);
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    if (mode === 'register' && password !== passwordAgain) {
      setError(new ApiError('VALIDATION_FAILED', 'Hasła nie są takie same.', 400));
      return;
    }
    setBusy(true);
    setError(null);
    try {
      if (mode === 'login') await login(username.trim(), password);
      else await register(username.trim(), password, code.trim());
      navigate(next, { replace: true });
    } catch (e) {
      setError(e instanceof ApiError ? e : new ApiError('HTTP_ERROR', 'Coś poszło nie tak.', 0));
      setBusy(false);
    }
  };

  const tab = (m: Mode, label: string) => (
    <button
      type="button"
      onClick={() => switchMode(m)}
      className={`flex-1 rounded-md py-2 text-sm font-semibold ${
        mode === m ? 'bg-white text-indigo-700 shadow-sm' : 'text-slate-500 hover:text-slate-800'
      }`}
    >
      {label}
    </button>
  );

  return (
    <Layout>
      <div className="mx-auto max-w-sm space-y-6">
        <div className="text-center">
          <h1 className="text-2xl font-bold">Konto gospodarza</h1>
          <p className="mt-1 text-sm text-slate-500">
            Potrzebne do tworzenia gier, tablic i kategorii. Gracze dołączają bez konta, samym PIN-em.
          </p>
        </div>

        <form onSubmit={submit} className="space-y-4 rounded-2xl bg-white p-6 shadow-sm ring-1 ring-slate-200">
          <div className="flex gap-1 rounded-lg bg-slate-100 p-1">
            {tab('login', 'Logowanie')}
            {tab('register', 'Nowe konto')}
          </div>

          <label className="block">
            <span className="text-sm font-medium text-slate-700">Login</span>
            <input
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              autoComplete="username"
              autoFocus
              maxLength={30}
              required
              className={field}
            />
          </label>
          <label className="block">
            <span className="text-sm font-medium text-slate-700">Hasło</span>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
              required
              className={field}
            />
            {mode === 'register' && <span className="mt-1 block text-xs text-slate-500">Co najmniej 8 znaków.</span>}
          </label>
          {mode === 'register' && (
            <>
              <label className="block">
                <span className="text-sm font-medium text-slate-700">Powtórz hasło</span>
                <input
                  type="password"
                  value={passwordAgain}
                  onChange={(e) => setPasswordAgain(e.target.value)}
                  autoComplete="new-password"
                  required
                  className={field}
                />
              </label>
              {registrationCodeRequired && (
                <label className="block">
                  <span className="text-sm font-medium text-slate-700">Kod rejestracji</span>
                  <input value={code} onChange={(e) => setCode(e.target.value)} autoComplete="off" required className={field} />
                  <span className="mt-1 block text-xs text-slate-500">Dostaniesz go od właściciela serwera.</span>
                </label>
              )}
            </>
          )}

          {error && <ApiErrorBanner error={error} />}

          <Button type="submit" busy={busy}>
            {mode === 'login' ? 'Zaloguj się' : 'Załóż konto'}
          </Button>
        </form>
      </div>
    </Layout>
  );
}

import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import Layout from '../components/Layout';
import { useAuth } from './authContext';

/** Host-only pages: without a login, go to /login and come back here afterwards. */
export default function RequireAuth({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <Layout>
        <p className="text-center text-sm text-slate-500">Wczytywanie…</p>
      </Layout>
    );
  }
  if (!user) {
    const next = location.pathname + location.search;
    return <Navigate to={`/login?next=${encodeURIComponent(next)}`} replace />;
  }
  return <>{children}</>;
}

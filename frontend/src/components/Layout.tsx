import type { ReactNode } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/authContext';
import ConnectionBadge from './ConnectionBadge';

const navClass = ({ isActive }: { isActive: boolean }) =>
  `text-sm font-medium hover:text-indigo-700 ${isActive ? 'text-indigo-700' : 'text-slate-600'}`;

/** @param wide wider content area (board editor) */
export default function Layout({ children, wide = false }: { children: ReactNode; wide?: boolean }) {
  const width = wide ? 'max-w-6xl' : 'max-w-4xl';
  const { user, loading, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = async () => {
    await logout();
    navigate('/');
  };

  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-slate-200 bg-white">
        <div className={`mx-auto flex ${width} flex-wrap items-center justify-between gap-x-4 gap-y-2 px-4 py-3`}>
          <div className="flex items-center gap-5">
            <Link to="/" className="text-lg font-bold tracking-tight text-indigo-700">
              Va Banque
            </Link>
            {user && (
              <>
                <NavLink to="/boards" className={navClass}>
                  Tablice
                </NavLink>
                <NavLink to="/categories" className={navClass}>
                  Kategorie
                </NavLink>
              </>
            )}
          </div>
          <div className="flex items-center gap-4">
            <ConnectionBadge />
            {!loading &&
              (user ? (
                <div className="flex items-center gap-3 text-sm">
                  <span className="max-w-[10rem] truncate text-slate-500" title="Zalogowany gospodarz">
                    {user.username}
                  </span>
                  <button type="button" onClick={handleLogout} className="font-medium text-slate-600 hover:text-indigo-700">
                    Wyloguj
                  </button>
                </div>
              ) : (
                <NavLink to="/login" className={navClass}>
                  Zaloguj się
                </NavLink>
              ))}
          </div>
        </div>
      </header>
      <main className={`mx-auto w-full ${width} flex-1 px-4 py-8`}>{children}</main>
    </div>
  );
}

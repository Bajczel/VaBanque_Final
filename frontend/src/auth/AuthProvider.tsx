import { type ReactNode, useCallback, useEffect, useMemo, useState } from 'react';
import * as authApi from '../api/auth';
import { UNAUTHORIZED_EVENT } from '../api/http';
import { AuthContext, type AuthState } from './authContext';

/** Keeps track of the logged-in host (checked with the server on start). */
export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<authApi.User | null>(null);
  const [loading, setLoading] = useState(true);
  const [registrationCodeRequired, setRegistrationCodeRequired] = useState(false);
  const [offline, setOffline] = useState(false);

  const refresh = useCallback(async () => {
    try {
      const session = await authApi.getSession();
      setUser(session.user);
      setRegistrationCodeRequired(session.registrationCodeRequired);
      setOffline(false);
    } catch {
      setOffline(true);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh]);

  // Retry while the backend is still starting.
  useEffect(() => {
    if (!offline) return;
    const timer = setInterval(refresh, 3000);
    return () => clearInterval(timer);
  }, [offline, refresh]);

  // A request answered 401: the session expired or the host logged out in another tab.
  useEffect(() => {
    const onUnauthorized = () => setUser(null);
    window.addEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, onUnauthorized);
  }, []);

  const value = useMemo<AuthState>(
    () => ({
      user,
      loading,
      registrationCodeRequired,
      login: async (username, password) => setUser(await authApi.login(username, password)),
      register: async (username, password, code) => setUser(await authApi.register(username, password, code)),
      logout: async () => {
        try {
          await authApi.logout();
        } finally {
          setUser(null);
          // New CSRF cookie for the anonymous session.
          refresh();
        }
      },
    }),
    [user, loading, registrationCodeRequired, refresh],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

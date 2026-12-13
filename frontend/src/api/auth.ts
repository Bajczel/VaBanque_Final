import { apiFetch } from './http';

export interface User {
  id: string;
  username: string;
}

export interface SessionInfo {
  /** null when nobody is logged in */
  user: User | null;
  /** Registration on this server needs a code from its owner. */
  registrationCodeRequired: boolean;
}

/** Current login; also gives the browser the CSRF cookie needed for later changes. */
export const getSession = () => apiFetch<SessionInfo>('/api/auth/session');

export const login = (username: string, password: string) =>
  apiFetch<User>('/api/auth/login', { method: 'POST', body: JSON.stringify({ username, password }) });

export const register = (username: string, password: string, registrationCode: string) =>
  apiFetch<User>('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify({ username, password, registrationCode: registrationCode || null }),
  });

export const logout = () => apiFetch<void>('/api/auth/logout', { method: 'POST' });

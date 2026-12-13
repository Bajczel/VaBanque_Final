import { CommandError, type ServerErrorCode } from '../realtime/protocol';

/** REST error: `errors` lists every problem (e.g. board validation with locations). */
export class ApiError extends CommandError {
  constructor(
    code: ServerErrorCode | 'HTTP_ERROR',
    message: string,
    readonly status: number,
    readonly errors: string[] = [],
  ) {
    super(code, message);
    this.name = 'ApiError';
  }
}

/** Fired when the server says the login session is gone (expired, logged out in another tab). */
export const UNAUTHORIZED_EVENT = 'vabanque:unauthorized';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/** CSRF token the server keeps in a readable cookie; changes must echo it in a header. */
function csrfToken(): string | null {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
  return match ? decodeURIComponent(match[1]) : null;
}

export async function apiFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const method = (init.method ?? 'GET').toUpperCase();
  const headers = new Headers(init.headers);
  if (init.body) headers.set('Content-Type', 'application/json');
  const token = SAFE_METHODS.has(method) ? null : csrfToken();
  if (token) headers.set('X-XSRF-TOKEN', token);

  let response: Response;
  try {
    response = await fetch(path, { ...init, headers, credentials: 'same-origin' });
  } catch {
    throw new ApiError('HTTP_ERROR', 'Brak połączenia z serwerem.', 0);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  const body = await response.json().catch(() => null);
  if (!response.ok) {
    if (response.status === 401 && body?.code === 'NOT_AUTHENTICATED') {
      window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
    }
    throw new ApiError(
      body?.code ?? 'HTTP_ERROR',
      body?.message ?? `Błąd serwera (HTTP ${response.status}).`,
      response.status,
      body?.errors ?? [],
    );
  }
  return body as T;
}

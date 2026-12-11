import type { AuthTokens } from './types';

const BASE = `${import.meta.env.VITE_API_BASE_URL ?? ''}/api/v1`;
const REFRESH_KEY = 'mineflow.refreshToken';

/** An RFC 9457 problem returned by the API, or a network failure. */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly type?: string,
    readonly fieldErrors: { field: string; message: string }[] = [],
    readonly correlationId?: string,
  ) {
    super(message);
  }

  /** The last path segment of the problem type, e.g. "duplicate-invoice". */
  get code(): string | undefined {
    return this.type?.split('/').pop();
  }
}

// Access tokens live only in memory. The refresh token is kept for the browser session so a reload
// does not sign the user out; it rotates on every use and is revoked on sign-out.
let accessToken: string | null = null;
let refreshInFlight: Promise<boolean> | null = null;
let onSessionExpired: () => void = () => undefined;

export const session = {
  set(tokens: AuthTokens) {
    accessToken = tokens.accessToken;
    sessionStorage.setItem(REFRESH_KEY, tokens.refreshToken);
  },
  clear() {
    accessToken = null;
    sessionStorage.removeItem(REFRESH_KEY);
  },
  refreshToken: () => sessionStorage.getItem(REFRESH_KEY),
  hasAccessToken: () => accessToken !== null,
  onExpired(callback: () => void) {
    onSessionExpired = callback;
  },
};

export async function refreshSession(): Promise<boolean> {
  const refreshToken = session.refreshToken();
  if (!refreshToken) return false;
  refreshInFlight ??= (async () => {
    try {
      const response = await fetch(`${BASE}/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
      if (!response.ok) {
        session.clear();
        return false;
      }
      session.set((await response.json()) as AuthTokens);
      return true;
    } catch {
      return false;
    } finally {
      refreshInFlight = null;
    }
  })();
  return refreshInFlight;
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  body?: unknown;
  form?: FormData;
  idempotencyKey?: string;
  anonymous?: boolean;
}

async function send(path: string, options: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json, application/problem+json, */*' };
  if (options.body !== undefined) headers['Content-Type'] = 'application/json';
  if (options.idempotencyKey) headers['Idempotency-Key'] = options.idempotencyKey;
  if (accessToken && !options.anonymous) headers.Authorization = `Bearer ${accessToken}`;
  return fetch(`${BASE}${path}`, {
    method: options.method ?? (options.body !== undefined || options.form ? 'POST' : 'GET'),
    headers,
    body: options.form ?? (options.body !== undefined ? JSON.stringify(options.body) : undefined),
  });
}

async function sendWithRefresh(path: string, options: RequestOptions): Promise<Response> {
  let response: Response;
  try {
    response = await send(path, options);
  } catch {
    throw new ApiError(0, 'MineFlow could not be reached. Check your connection and try again.');
  }
  if (response.status === 401 && !options.anonymous) {
    if (await refreshSession()) {
      response = await send(path, options);
    }
    if (response.status === 401) {
      session.clear();
      onSessionExpired();
    }
  }
  if (!response.ok) throw await toError(response);
  return response;
}

async function toError(response: Response): Promise<ApiError> {
  try {
    const problem = await response.json();
    return new ApiError(response.status, problem.detail ?? problem.title ?? `Request failed (${response.status})`,
      problem.type, problem.errors ?? [], problem.correlationId);
  } catch {
    const message = response.status === 401 ? 'Your session has ended. Sign in again.'
      : response.status === 403 ? 'You do not have permission to do this.'
        : `Request failed (${response.status}).`;
    return new ApiError(response.status, message);
  }
}

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const response = await sendWithRefresh(path, options);
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

/** Downloads a binary response and saves it with the server-provided file name. */
export async function download(path: string, method: 'GET' | 'POST' = 'GET'): Promise<Response> {
  const response = await sendWithRefresh(path, { method });
  const disposition = response.headers.get('Content-Disposition') ?? '';
  const name = /filename="?([^";]+)"?/.exec(disposition)?.[1] ?? 'download';
  const blob = await response.clone().blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return response;
}

export function newIdempotencyKey(): string {
  return crypto.randomUUID();
}

export function query(params: Record<string, string | number | boolean | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') search.set(key, String(value));
  }
  const text = search.toString();
  return text ? `?${text}` : '';
}

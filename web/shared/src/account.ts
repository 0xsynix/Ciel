/**
 * The Ciel account contract shared by the web app, the extension and the
 * desktop app (the Kotlin twin is shared/.../account/CielAccount.kt). The
 * server is backend/accounts; see its README section for the routes.
 */
export type CielProvider = 'google' | 'discord';

export interface CielUser {
  id: string;
  name: string;
  avatar?: string;
  provider: string;
}

export interface CielSession {
  token: string;
  /** Unix milliseconds. */
  expiresAt: number;
  user: CielUser;
}

/** The server said the token is missing, expired or revoked: the client is signed out. */
export class SignedOutError extends Error {
  constructor() {
    super('Signed out of your Ciel account');
    this.name = 'SignedOutError';
  }
}

const base64Url = (bytes: Uint8Array): string =>
  btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

export function randomString(byteLength = 32): string {
  return base64Url(crypto.getRandomValues(new Uint8Array(byteLength)));
}

/** A PKCE verifier and its S256 challenge (RFC 7636). */
export async function pkcePair(): Promise<{ verifier: string; challenge: string }> {
  const verifier = randomString(48);
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
  return { verifier, challenge: base64Url(new Uint8Array(digest)) };
}

const trimServer = (server: string) => server.replace(/\/+$/, '');

export function startUrl(
  server: string,
  provider: CielProvider,
  params: { redirectUri: string; state: string; challenge: string },
): string {
  const query = new URLSearchParams({
    redirect_uri: params.redirectUri,
    state: params.state,
    code_challenge: params.challenge,
    code_challenge_method: 'S256',
  });
  return `${trimServer(server)}/api/auth/${provider}/start?${query}`;
}

export async function fetchProviders(server: string, fetcher: typeof fetch = fetch): Promise<CielProvider[]> {
  if (!server) return [];
  const response = await fetcher(`${trimServer(server)}/api/auth/providers`);
  if (!response.ok) return [];
  const body = (await response.json()) as { providers?: unknown };
  return Array.isArray(body.providers)
    ? body.providers.filter((p): p is CielProvider => p === 'google' || p === 'discord')
    : [];
}

function toSession(body: unknown): CielSession {
  const b = body as { token?: unknown; expires_at?: unknown; user?: CielUser };
  if (typeof b.token !== 'string' || typeof b.expires_at !== 'number' || typeof b.user?.id !== 'string') {
    throw new Error('The Ciel server sent an unexpected sign-in answer');
  }
  return { token: b.token, expiresAt: b.expires_at, user: b.user };
}

export async function exchangeCode(
  server: string,
  code: string,
  verifier: string,
  deviceName: string,
  fetcher: typeof fetch = fetch,
): Promise<CielSession> {
  const response = await fetcher(`${trimServer(server)}/api/auth/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ code, code_verifier: verifier, device_name: deviceName }),
  });
  if (!response.ok) throw new Error('Sign-in did not finish. Try again.');
  return toSession(await response.json());
}

export const sessionLive = (session: CielSession | null, now = Date.now()): session is CielSession =>
  session !== null && session.expiresAt > now;

/** A request to an account route; a 401 becomes [SignedOutError] so every caller signs out the same way. */
export async function accountFetch(
  server: string,
  session: CielSession,
  path: string,
  init: RequestInit = {},
  fetcher: typeof fetch = fetch,
): Promise<Response> {
  const headers = new Headers(init.headers);
  headers.set('Authorization', `Bearer ${session.token}`);
  const response = await fetcher(`${trimServer(server)}${path}`, { ...init, headers });
  if (response.status === 401) throw new SignedOutError();
  return response;
}

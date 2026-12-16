import { describe, expect, it } from 'vitest';
import { accountFetch, exchangeCode, fetchProviders, pkcePair, sessionLive, SignedOutError, startUrl } from './account';

const json = (status: number, body: unknown) =>
  (async () => new Response(JSON.stringify(body), { status })) as unknown as typeof fetch;

describe('Ciel account contract', () => {
  it('makes an S256 challenge the server can check', async () => {
    const { verifier, challenge } = await pkcePair();
    expect(verifier.length).toBeGreaterThanOrEqual(43);
    expect(challenge).toHaveLength(43);
    expect(challenge).not.toMatch(/[+/=]/);
    const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
    const expected = btoa(String.fromCharCode(...new Uint8Array(digest))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
    expect(expected).toBe(challenge);
  });

  it('builds the start URL the server expects', () => {
    const url = new URL(startUrl('https://srv.test/', 'google', { redirectUri: 'ciel://auth/callback', state: 's', challenge: 'c' }));
    expect(url.pathname).toBe('/api/auth/google/start');
    expect(Object.fromEntries(url.searchParams)).toEqual({
      redirect_uri: 'ciel://auth/callback', state: 's', code_challenge: 'c', code_challenge_method: 'S256',
    });
  });

  it('reads the session and rejects a malformed answer', async () => {
    const user = { id: 'u1', name: 'Ada', provider: 'google' };
    await expect(exchangeCode('https://srv.test', 'c', 'v', 'Web', json(200, { token: 't', expires_at: 5, user })))
      .resolves.toEqual({ token: 't', expiresAt: 5, user });
    await expect(exchangeCode('https://srv.test', 'c', 'v', 'Web', json(200, { token: 't' }))).rejects.toThrow();
    await expect(exchangeCode('https://srv.test', 'c', 'v', 'Web', json(400, { error: 'invalid_grant' }))).rejects.toThrow();
  });

  it('treats 401 as signed out and keeps other answers', async () => {
    const session = { token: 't', expiresAt: Date.now() + 1000, user: { id: 'u', name: 'A', provider: 'google' } };
    await expect(accountFetch('https://srv.test', session, '/api/me', {}, json(401, {}))).rejects.toBeInstanceOf(SignedOutError);
    expect((await accountFetch('https://srv.test', session, '/api/me', {}, json(200, {}))).status).toBe(200);
  });

  it('knows an expired session from a live one', () => {
    const user = { id: 'u', name: 'A', provider: 'google' };
    expect(sessionLive(null)).toBe(false);
    expect(sessionLive({ token: 't', expiresAt: 100, user }, 100)).toBe(false);
    expect(sessionLive({ token: 't', expiresAt: 101, user }, 100)).toBe(true);
  });

  it('lists only providers it knows, and none without a server', async () => {
    expect(await fetchProviders('', json(200, { providers: ['google'] }))).toEqual([]);
    expect(await fetchProviders('https://srv.test', json(200, { providers: ['google', 'myspace', 'discord'] }))).toEqual(['google', 'discord']);
  });
});

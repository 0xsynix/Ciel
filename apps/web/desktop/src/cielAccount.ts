import { safeStorage } from 'electron';
import { existsSync, mkdirSync, readFileSync, unlinkSync, writeFileSync } from 'node:fs';
import { hostname } from 'node:os';
import { dirname, join } from 'node:path';
import { exchangeCode, sessionLive, startUrl, type CielProvider, type CielSession } from '@ciel/shared/account';
import { appRoot } from './appPaths';
import { interactiveAuthorization } from './driveBackup';

/**
 * The desktop's Ciel account session. Sign-in runs in the system browser and
 * returns to a loopback port; the session is kept encrypted with the OS
 * keychain (safeStorage) and handed to the page only in memory.
 */
const sessionFile = () => join(appRoot(), 'account', 'session.bin');

function readSession(): CielSession | null {
  if (!existsSync(sessionFile()) || !safeStorage.isEncryptionAvailable()) return null;
  try {
    const session = JSON.parse(safeStorage.decryptString(readFileSync(sessionFile()))) as CielSession;
    return sessionLive(session) ? session : null;
  } catch {
    return null;
  }
}

function writeSession(session: CielSession | null): void {
  if (!session) {
    if (existsSync(sessionFile())) unlinkSync(sessionFile());
    return;
  }
  if (!safeStorage.isEncryptionAvailable()) throw new Error('Secure storage is not available on this computer');
  mkdirSync(dirname(sessionFile()), { recursive: true });
  writeFileSync(sessionFile(), safeStorage.encryptString(JSON.stringify(session)));
}

/** Only https servers, or plain http on this machine for development. */
export function validServer(server: unknown): server is string {
  if (typeof server !== 'string') return false;
  try {
    const url = new URL(server);
    return url.protocol === 'https:' || (url.protocol === 'http:' && ['localhost', '127.0.0.1'].includes(url.hostname));
  } catch {
    return false;
  }
}

export const accountSession = (): CielSession | null => readSession();

export async function accountSignIn(server: unknown, provider: unknown): Promise<CielSession> {
  if (!validServer(server) || (provider !== 'google' && provider !== 'discord')) throw new Error('Bad sign-in request');
  const label = provider === 'google' ? 'Google' : 'Discord';
  const auth = await interactiveAuthorization(label, (p) =>
    startUrl(server, provider as CielProvider, { redirectUri: p.redirectUri, state: p.state, challenge: p.challenge }));
  const session = await exchangeCode(server, auth.code, auth.codeVerifier, `Ciel desktop (${hostname()})`);
  writeSession(session);
  return session;
}

/** Forgets the session here; the server is told first when [everywhere] or to end this one. */
export async function accountSignOut(server: unknown, everywhere: unknown): Promise<void> {
  const session = readSession();
  writeSession(null);
  if (!session || !validServer(server)) return;
  await fetch(`${server.replace(/\/+$/, '')}/api/auth/${everywhere === true ? 'logout-all' : 'logout'}`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${session.token}` },
    signal: AbortSignal.timeout(10_000),
  }).catch(() => undefined);
}

/** The page reports a 401 here, so a revoked session is dropped from disk too. */
export function accountForget(): void {
  writeSession(null);
}

import { app, safeStorage, shell } from 'electron';
import { createServer } from 'node:http';
import { createHash, randomBytes } from 'node:crypto';
import { existsSync, mkdirSync, readFileSync, writeFileSync, unlinkSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { gunzipSync, gzipSync } from 'node:zlib';
import { normalizeStoredBuckets, type StoredBucket } from '@ciel/shared/replay';
import { appRoot } from './appPaths';
import { localReplayForDrive, readPeers, writePeers, type ReplayPeer } from './replayStore';

const CLIENT_ID = '1974165246-8pfr5tmv2mcoeenip6l25ltrkvch590k.apps.googleusercontent.com';
const SCOPE = 'https://www.googleapis.com/auth/drive.appdata';
const API = 'https://www.googleapis.com/drive/v3';
const UPLOAD = 'https://www.googleapis.com/upload/drive/v3';
const FIELDS = 'id,name,md5Checksum,modifiedTime,size,appProperties';
const KIND = 'kind';
const DEVICE = 'device';
const REPLAY = 'replay';

interface DriveFile {
  id: string;
  name: string;
  modifiedTime: string;
  appProperties: Record<string, string>;
}

interface DeviceIdentity {
  installId: string;
  deviceId: string;
  name: string;
}

interface DeviceManifest {
  schema: number;
  deviceId: string;
  name: string;
  ownerInstall: string;
  updatedAt: number;
  versionName: string;
  months: Record<string, string>;
  settings: Record<string, unknown>;
}

const tokenFile = () => join(app.getPath('userData'), 'google-drive-refresh.enc');
const identityFile = () => join(appRoot(), 'config', 'drive-identity.json');

let memoryAccess: { value: string; expiresAt: number } | null = null;

function readRefreshToken(): string | null {
  if (!existsSync(tokenFile()) || !safeStorage.isEncryptionAvailable()) return null;
  try {
    return safeStorage.decryptString(readFileSync(tokenFile()));
  } catch {
    return null;
  }
}

function saveRefreshToken(value: string): void {
  if (!safeStorage.isEncryptionAvailable()) throw new Error('Secure token storage is not available on this computer');
  const path = tokenFile();
  mkdirSync(dirname(path), { recursive: true });
  writeFileSync(path, safeStorage.encryptString(value));
}

export async function driveStatus(): Promise<{ connected: boolean }> {
  return { connected: readRefreshToken() !== null };
}

function base64Url(bytes: Buffer): string {
  return bytes.toString('base64').replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_');
}

export interface LoopbackParams {
  redirectUri: string;
  state: string;
  challenge: string;
}

/** A browser sign-in that returns to a one-shot 127.0.0.1 port (RFC 8252), with PKCE. Used for Drive and Ciel accounts. */
export async function interactiveAuthorization(
  label: string,
  authorizeUrl: (params: LoopbackParams) => string,
): Promise<{ code: string; redirectUri: string; codeVerifier: string }> {
  const verifier = base64Url(randomBytes(48));
  const challenge = base64Url(createHash('sha256').update(verifier).digest());
  const state = base64Url(randomBytes(24));
  const server = createServer();
  const codeResult = new Promise<string>((resolve, reject) => {
    server.on('request', (request, response) => {
      const callback = new URL(request.url ?? '/', 'http://127.0.0.1');
      if (callback.pathname !== '/') {
        response.writeHead(404).end();
        return;
      }
      if (callback.searchParams.get('state') !== state) {
        response.writeHead(400, { 'Content-Type': 'text/plain; charset=utf-8' }).end('Sign-in state did not match. You can close this tab.');
        reject(new Error(`${label} sign-in state did not match`));
        return;
      }
      const error = callback.searchParams.get('error');
      const code = callback.searchParams.get('code');
      response.writeHead(error || !code ? 400 : 200, { 'Content-Type': 'text/html; charset=utf-8' });
      response.end(error || !code
        ? `<!doctype html><title>Ciel sign-in</title><p>${label} sign-in did not finish. You can close this tab.</p>`
        : '<!doctype html><title>Ciel sign-in</title><p>You’re linked. Close this tab and go back to Ciel.</p>');
      if (error) reject(new Error(`${label} sign-in failed: ${error}`));
      else if (code) resolve(code);
      else reject(new Error(`${label} did not return an authorization code`));
    });
  });

  const listening = new Promise<void>((resolve, reject) => {
    server.once('error', reject);
    server.listen(0, '127.0.0.1', resolve);
  });
  await listening;
  const address = server.address();
  if (!address || typeof address === 'string') throw new Error(`Could not start the local ${label} sign-in callback`);
  const redirectUri = `http://127.0.0.1:${address.port}`;
  const url = authorizeUrl({ redirectUri, state, challenge });
  let timeoutId: ReturnType<typeof setTimeout>;
  const timeout = new Promise<never>((_, reject) => {
    timeoutId = setTimeout(() => reject(new Error(`${label} sign-in expired before it finished`)), 180_000);
  });
  try {
    await shell.openExternal(url);
    const code = await Promise.race([codeResult, timeout]);
    return { code, redirectUri, codeVerifier: verifier };
  } finally {
    clearTimeout(timeoutId!);
    server.close();
  }
}

export async function driveSignIn(): Promise<{ connected: boolean }> {
  const authorization = await interactiveAuthorization('Google', ({ redirectUri, state, challenge }) => {
    const url = new URL('https://accounts.google.com/o/oauth2/v2/auth');
    url.search = new URLSearchParams({
      client_id: CLIENT_ID,
      redirect_uri: redirectUri,
      response_type: 'code',
      scope: SCOPE,
      state,
      code_challenge: challenge,
      code_challenge_method: 'S256',
      access_type: 'offline',
      prompt: 'consent',
    }).toString();
    return url.toString();
  });
  const form = new URLSearchParams({
    client_id: CLIENT_ID,
    code: authorization.code,
    code_verifier: authorization.codeVerifier,
    grant_type: 'authorization_code',
    redirect_uri: authorization.redirectUri,
  });
  const response = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: form,
    signal: AbortSignal.timeout(60_000),
  });
  const payload = await response.json() as Record<string, unknown>;
  const access = payload.access_token;
  const refresh = payload.refresh_token;
  if (!response.ok || typeof access !== 'string') {
    throw new Error(typeof payload.error_description === 'string' ? payload.error_description : 'Google did not complete sign-in');
  }
  if (typeof refresh !== 'string') throw new Error('Google did not return a refresh token; try signing in again');
  saveRefreshToken(refresh);
  memoryAccess = { value: access, expiresAt: Date.now() + 3_000_000 };
  // Confirm the requested scope was granted before reporting connected.
  await driveRequest('/about?fields=user(emailAddress)', access);
  return { connected: true };
}

export async function driveSignOut(): Promise<void> {
  const refresh = readRefreshToken();
  memoryAccess = null;
  if (existsSync(tokenFile())) unlinkSync(tokenFile());
  if (refresh) {
    const body = new URLSearchParams({ token: refresh });
    await fetch('https://oauth2.googleapis.com/revoke', {
      method: 'POST',
      headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
      body,
      signal: AbortSignal.timeout(10_000),
    }).catch(() => undefined);
  }
}

async function accessToken(): Promise<string> {
  if (memoryAccess && memoryAccess.expiresAt > Date.now() + 60_000) return memoryAccess.value;
  const refresh = readRefreshToken();
  if (!refresh) throw new Error('Connect Google Drive first');
  const response = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ client_id: CLIENT_ID, refresh_token: refresh, grant_type: 'refresh_token' }),
    signal: AbortSignal.timeout(30_000),
  });
  const payload = await response.json() as Record<string, unknown>;
  if (!response.ok || typeof payload.access_token !== 'string') {
    if (payload.error === 'invalid_grant') {
      memoryAccess = null;
      if (existsSync(tokenFile())) unlinkSync(tokenFile());
      throw new Error('Google sign-in expired. Connect Drive again.');
    }
    throw new Error(typeof payload.error_description === 'string' ? payload.error_description : 'Could not refresh Google sign-in');
  }
  const expires = typeof payload.expires_in === 'number' ? payload.expires_in : 3600;
  memoryAccess = { value: payload.access_token, expiresAt: Date.now() + expires * 1000 };
  return memoryAccess.value;
}

async function driveRequest(path: string, token: string, init?: RequestInit): Promise<Response> {
  const response = await fetch(path.startsWith('http') ? path : `${API}${path}`, {
    ...init,
    headers: { Authorization: `Bearer ${token}`, ...(init?.headers ?? {}) },
    signal: init?.signal ?? AbortSignal.timeout(60_000),
  });
  if (response.ok) return response;
  const body = await response.json().catch(() => ({})) as { error?: { message?: string } };
  throw new Error(body.error?.message ?? `Google Drive request failed (HTTP ${response.status})`);
}

async function driveJson(path: string, token: string, init?: RequestInit): Promise<Record<string, unknown>> {
  return await (await driveRequest(path, token, init)).json() as Record<string, unknown>;
}

async function listFiles(token: string): Promise<DriveFile[]> {
  const files: DriveFile[] = [];
  let pageToken: string | undefined;
  do {
    const url = new URL(`${API}/files`);
    url.searchParams.set('spaces', 'appDataFolder');
    url.searchParams.set('q', 'trashed = false');
    url.searchParams.set('fields', `nextPageToken,files(${FIELDS})`);
    url.searchParams.set('pageSize', '1000');
    if (pageToken) url.searchParams.set('pageToken', pageToken);
    const payload = await driveJson(url.toString(), token);
    for (const raw of Array.isArray(payload.files) ? payload.files : []) {
      if (!raw || typeof raw !== 'object') continue;
      const row = raw as Record<string, unknown>;
      if (typeof row.id !== 'string') continue;
      const properties = row.appProperties && typeof row.appProperties === 'object'
        ? Object.fromEntries(Object.entries(row.appProperties as Record<string, unknown>).filter((entry): entry is [string, string] => typeof entry[1] === 'string'))
        : {};
      files.push({ id: row.id, name: typeof row.name === 'string' ? row.name : '', modifiedTime: typeof row.modifiedTime === 'string' ? row.modifiedTime : '', appProperties: properties });
    }
    pageToken = typeof payload.nextPageToken === 'string' ? payload.nextPageToken : undefined;
  } while (pageToken);
  return files;
}

async function putFile(token: string, name: string, bytes: Buffer, properties: Record<string, string>, existingId?: string): Promise<void> {
  const boundary = `ciel_${randomBytes(18).toString('hex')}`;
  const metadata = JSON.stringify({
    name,
    mimeType: 'application/gzip',
    appProperties: properties,
    ...(existingId ? {} : { parents: ['appDataFolder'] }),
  });
  const head = Buffer.from(`--${boundary}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n${metadata}\r\n--${boundary}\r\nContent-Type: application/gzip\r\n\r\n`);
  const tail = Buffer.from(`\r\n--${boundary}--`);
  const body = Buffer.concat([head, bytes, tail]);
  const endpoint = existingId ? `${UPLOAD}/files/${encodeURIComponent(existingId)}` : `${UPLOAD}/files`;
  const url = new URL(endpoint);
  url.searchParams.set('uploadType', 'multipart');
  url.searchParams.set('fields', FIELDS);
  await driveRequest(url.toString(), token, {
    method: existingId ? 'PATCH' : 'POST',
    headers: { 'Content-Type': `multipart/related; boundary=${boundary}` },
    body: body as unknown as BodyInit,
  });
}

function identity(): DeviceIdentity {
  const path = identityFile();
  try {
    const row = JSON.parse(readFileSync(path, 'utf8')) as Partial<DeviceIdentity>;
    if (typeof row.installId === 'string' && typeof row.deviceId === 'string') {
      return { installId: row.installId, deviceId: row.deviceId, name: typeof row.name === 'string' ? row.name : 'Ciel Desktop' };
    }
  } catch { /* create a new identity */ }
  const newIdentity = { installId: randomBytes(16).toString('hex'), deviceId: randomBytes(16).toString('hex'), name: 'Ciel Desktop' };
  mkdirSync(join(path, '..'), { recursive: true });
  writeFileSync(path, JSON.stringify(newIdentity, null, 2));
  return newIdentity;
}

async function downloadFile(token: string, id: string): Promise<Buffer> {
  const response = await driveRequest(`/files/${encodeURIComponent(id)}?alt=media`, token);
  return Buffer.from(await response.arrayBuffer());
}

export async function syncDriveReplay(): Promise<{ devices: number; downloaded: number; uploaded: number; months: number }> {
  const token = await accessToken();
  const me = identity();
  let files = await listFiles(token);
  const manifests = new Map<string, DriveFile>();
  const replayFiles = new Map<string, Map<string, DriveFile>>();
  for (const file of files) {
    const { kind, deviceId, month } = file.appProperties;
    if (!deviceId) continue;
    if (kind === DEVICE) manifests.set(deviceId, file);
    if (kind === REPLAY && month) {
      const months = replayFiles.get(deviceId) ?? new Map<string, DriveFile>();
      months.set(month, file);
      replayFiles.set(deviceId, months);
    }
  }

  const ownBuckets = normalizeStoredBuckets(localReplayForDrive());
  const ownHashes: Record<string, string> = {};
  let uploaded = 0;
  for (const bucket of ownBuckets) {
    const bytes = Buffer.from(JSON.stringify(bucket));
    ownHashes[bucket.month] = createHash('sha256').update(bytes).digest('hex');
    const existing = replayFiles.get(me.deviceId)?.get(bucket.month);
    await putFile(token, `replay-${me.deviceId}-${bucket.month}.json.gz`, gzipSync(bytes), {
      kind: REPLAY,
      deviceId: me.deviceId,
      month: bucket.month,
    }, existing?.id);
    uploaded++;
  }

  const manifest: DeviceManifest = {
    schema: 1,
    deviceId: me.deviceId,
    name: me.name,
    ownerInstall: me.installId,
    updatedAt: Date.now(),
    versionName: app.getVersion(),
    months: ownHashes,
    settings: {},
  };
  const ownManifestFile = manifests.get(me.deviceId);
  await putFile(token, `device-${me.deviceId}.json.gz`, gzipSync(Buffer.from(JSON.stringify(manifest))), {
    kind: DEVICE,
    deviceId: me.deviceId,
  }, ownManifestFile?.id);

  files = await listFiles(token);
  const remoteManifests = files.filter((file) => file.appProperties[KIND] === DEVICE && file.appProperties.deviceId);
  const monthFiles = new Map<string, Map<string, DriveFile>>();
  for (const file of files.filter((item) => item.appProperties[KIND] === REPLAY)) {
    const deviceId = file.appProperties.deviceId;
    const month = file.appProperties.month;
    if (!deviceId || !month) continue;
    const months = monthFiles.get(deviceId) ?? new Map<string, DriveFile>();
    months.set(month, file);
    monthFiles.set(deviceId, months);
  }

  const peers: ReplayPeer[] = [];
  let downloaded = 0;
  for (const manifestFile of remoteManifests) {
    const deviceId = manifestFile.appProperties.deviceId!;
    if (deviceId === me.deviceId) continue;
    let manifest: DeviceManifest;
    try {
      manifest = JSON.parse(gunzipSync(await downloadFile(token, manifestFile.id)).toString('utf8')) as DeviceManifest;
      if (manifest.deviceId !== deviceId || !manifest.months || typeof manifest.months !== 'object') continue;
    } catch {
      continue;
    }
    const months: StoredBucket[] = [];
    for (const month of Object.keys(manifest.months).sort()) {
      const remote = monthFiles.get(deviceId)?.get(month);
      if (!remote) continue;
      try {
        const parsed = JSON.parse(gunzipSync(await downloadFile(token, remote.id)).toString('utf8')) as unknown;
        const [bucket] = normalizeStoredBuckets([parsed]);
        if (!bucket || bucket.month !== month) continue;
        months.push(bucket);
        downloaded++;
      } catch {
        // A partial/corrupt month is ignored while other devices keep syncing.
      }
    }
    peers.push({ deviceId, name: manifest.name || 'Device', updatedAt: manifest.updatedAt || 0, months });
  }
  writePeers(peers);
  return { devices: peers.length + 1, downloaded, uploaded, months: ownBuckets.length };
}

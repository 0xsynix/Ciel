import { app, dialog, type MessageBoxOptions } from 'electron';
import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from 'node:fs';
import { stat } from 'node:fs/promises';
import { dirname, join } from 'node:path';
import { mergeBuckets, normalizeStoredBuckets, normalizeUndatedReplay, type CielBackup, type PrefValue, type ReplayImportResult, type ReplaySnapshot, type StoredBucket, type UndatedReplay } from '@ciel/shared/replay';
import { appRoot } from './appPaths';
import { configGet, configSet } from './configStore';
import { readReplayArchiveBytes, readReplayDatabaseBytes } from './replayArchive';
import { parseReplayJsonBackup } from './replayFile';

export interface ReplayPeer {
  deviceId: string;
  name: string;
  updatedAt: number;
  months: StoredBucket[];
}

function localFile(): string {
  return join(appRoot(), 'config', 'listening.json');
}

function peersFile(): string {
  return join(appRoot(), 'config', 'listening-peers.json');
}

function undatedFile(): string {
  return join(appRoot(), 'config', 'listening-undated.json');
}

function readBuckets(path: string): StoredBucket[] {
  if (!existsSync(path)) return [];
  try {
    return normalizeStoredBuckets(JSON.parse(readFileSync(path, 'utf8')));
  } catch {
    return [];
  }
}

function readUndated(): UndatedReplay[] {
  const path = undatedFile();
  if (!existsSync(path)) return [];
  try {
    return normalizeUndatedReplay(JSON.parse(readFileSync(path, 'utf8')));
  } catch {
    return [];
  }
}

function writeAtomically(path: string, value: unknown): void {
  mkdirSync(dirname(path), { recursive: true });
  const temporary = `${path}.tmp`;
  writeFileSync(temporary, JSON.stringify(value));
  renameSync(temporary, path);
}

function safeConfig(): Record<string, unknown> {
  const config = configGet();
  const result: Record<string, unknown> = {};
  // The signature API URL is user-configured and may contain private routing
  // information, so portable Replay backups contain preferences only.
  for (const key of ['player', 'history', 'spotify', 'apple']) {
    const value = config[key];
    if (value && typeof value === 'object' && !Array.isArray(value)) result[key] = value;
  }
  return result;
}

function backupSettings(): Record<string, PrefValue> {
  return {
    'desktop.config': { type: 'string', value: JSON.stringify(safeConfig()) },
  };
}

function restoreDesktopConfig(settings: Record<string, PrefValue>): void {
  const raw = settings['desktop.config'];
  if (raw?.type !== 'string' || typeof raw.value !== 'string') return;
  try {
    const parsed = JSON.parse(raw.value) as unknown;
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) return;
    const allow = new Set(['player', 'history', 'spotify', 'apple']);
    const patch = Object.fromEntries(Object.entries(parsed).filter(([key, value]) => allow.has(key) && value && typeof value === 'object' && !Array.isArray(value)));
    configSet(patch);
  } catch {
    // An unsupported older desktop settings value doesn't prevent its listening
    // history from being imported.
  }
}

export function replayGet(): ReplaySnapshot {
  const peerState = readPeers();
  return { local: readBuckets(localFile()), peers: peerState, undated: readUndated() };
}

export function replaySave(value: unknown): ReplaySnapshot {
  const local = normalizeStoredBuckets(value);
  writeAtomically(localFile(), local);
  return { local, peers: readPeers(), undated: readUndated() };
}

export function replaySaveNow(value: unknown): void {
  try {
    const local = normalizeStoredBuckets(value);
    writeAtomically(localFile(), local);
  } catch (error) {
    console.warn('Ciel: could not save Replay history', error);
  }
}

export function readPeers(): ReplayPeer[] {
  if (!existsSync(peersFile())) return [];
  try {
    const value = JSON.parse(readFileSync(peersFile(), 'utf8')) as unknown;
    if (!Array.isArray(value)) return [];
    return value.flatMap((item) => {
      if (!item || typeof item !== 'object' || Array.isArray(item)) return [];
      const row = item as Record<string, unknown>;
      if (typeof row.deviceId !== 'string') return [];
      return [{
        deviceId: row.deviceId,
        name: typeof row.name === 'string' ? row.name : 'Device',
        updatedAt: typeof row.updatedAt === 'number' ? row.updatedAt : 0,
        months: normalizeStoredBuckets(row.months),
      }];
    });
  } catch {
    return [];
  }
}

export function writePeers(peers: ReplayPeer[]): void {
  writeAtomically(peersFile(), peers.map((peer) => ({
    ...peer,
    months: normalizeStoredBuckets(peer.months),
  })));
}

export function localReplayForDrive(): StoredBucket[] {
  return readBuckets(localFile());
}

export function exportReplayBackup(): Promise<{ canceled: boolean; path?: string }> {
  const suggested = `ciel-backup-${new Date().toISOString().slice(0, 10)}.json`;
  return dialog.showSaveDialog({
    title: 'Export Ciel listening history',
    defaultPath: suggested,
    filters: [{ name: 'Ciel JSON backup', extensions: ['json'] }, { name: 'All files', extensions: ['*'] }],
  }).then(({ canceled, filePath }) => {
    if (canceled || !filePath) return { canceled: true };
    const backup: CielBackup = {
      app: 'ciel',
      version: 1,
      versionName: app.getVersion(),
      exportedAt: new Date().toISOString(),
      settings: backupSettings(),
      // Android's portable Backup JSON contains this device's own partition;
      // remote device partitions remain separate and are merged for Replay.
      listening: readBuckets(localFile()),
      ...(readUndated().length ? { undated: readUndated() } : {}),
    };
    writeAtomically(filePath, backup);
    return { canceled: false, path: filePath };
  });
}

export async function importReplayBackup(): Promise<ReplayImportResult> {
  const chosen = await dialog.showOpenDialog({
    title: 'Import Ciel listening history',
    properties: ['openFile'],
    filters: [
      { name: 'Ciel and compatible JSON or gzip backups', extensions: ['json', 'ciel', 'daze', 'gz'] },
      { name: 'Ciel, Haze, and legacy listening archives', extensions: ['zip', 'backup', 'db', 'sqlite', 'sqlite3'] },
      { name: 'All files', extensions: ['*'] },
    ],
  });
  if (chosen.canceled || !chosen.filePaths[0]) return { imported: false, months: 0, tracks: 0, source: '' };
  try {
    const path = chosen.filePaths[0]!;
    const fileStat = await stat(path);
    const bytes = readFileSync(path);
    const archive = bytes.length >= 4 && bytes[0] === 0x50 && bytes[1] === 0x4b && [0x03, 0x05, 0x07].includes(bytes[2]!) && [0x04, 0x06, 0x08].includes(bytes[3]!);
    const database = bytes.length >= 16 && bytes.subarray(0, 16).toString('binary') === 'SQLite format 3\u0000';
    const gzip = bytes.length >= 2 && bytes[0] === 0x1f && bytes[1] === 0x8b;
    const maxMb = archive ? 512 : database ? 256 : 100;
    if (fileStat.size > maxMb * 1024 * 1024) throw new Error(`That backup is larger than ${maxMb} MB`);
    const parsed: ReturnType<typeof parseReplayJsonBackup> = archive || database
      ? (() => {
          const value = archive ? readReplayArchiveBytes(bytes) : readReplayDatabaseBytes(bytes);
          const file: CielBackup = {
            app: value.app,
            version: 1,
            versionName: '',
            exportedAt: '',
            settings: {},
            listening: value.buckets,
            ...(value.undated?.length ? { undated: value.undated } : {}),
          };
          return {
            file,
            buckets: value.buckets,
            unknownDurationPlays: value.unknownDurationPlays ?? value.buckets.reduce((total, bucket) => total + bucket.tracks.reduce((count, track) => count + (track.ms === 0 ? track.plays : 0), 0), 0),
          };
        })()
      : parseReplayJsonBackup(bytes, gzip);
    const tracks = parsed.buckets.reduce((total, bucket) => total + bucket.tracks.length, 0);
    const historyEntries = new Set(parsed.buckets.flatMap((bucket) => bucket.history.map((entry) => entry.id))).size;
    const undatedTracks = parsed.file.undated?.reduce((total, item) => total + item.tracks.length, 0) ?? 0;
    if (!parsed.buckets.length && !undatedTracks) throw new Error('That backup contains no importable listening history');
    const confirmation: MessageBoxOptions = {
      type: 'warning',
      title: 'Replace desktop listening history?',
      message: 'Import this Ciel backup?',
      detail: `${parsed.buckets.length} dated months, ${tracks} dated tracks, ${historyEntries} individual listens, and ${undatedTracks} undated tracks will replace the listening history stored on this computer. ${parsed.unknownDurationPlays} plays have no measured listening time in the source file. Drive backups and other devices remain separate.`,
      buttons: ['Restore a backup', 'Cancel'],
      defaultId: 1,
      cancelId: 1,
      noLink: true,
    };
    const answer = await dialog.showMessageBox(confirmation);
    if (answer.response !== 0) return { imported: false, months: 0, tracks: 0, source: parsed.file.app };
    writeAtomically(localFile(), parsed.buckets);
    writeAtomically(undatedFile(), normalizeUndatedReplay(parsed.file.undated));
    restoreDesktopConfig(parsed.file.settings);
    return { imported: true, months: parsed.buckets.length, tracks, source: parsed.file.app, undatedTracks, unknownDurationPlays: parsed.unknownDurationPlays, historyEntries };
  } catch (error) {
    return { imported: false, months: 0, tracks: 0, source: '', error: error instanceof Error ? error.message : String(error) };
  }
}

export function replayAllBuckets(): StoredBucket[] {
  const peerBuckets = readPeers().flatMap((peer) => peer.months);
  return mergeBuckets([...readBuckets(localFile()), ...peerBuckets]);
}

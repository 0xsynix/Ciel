import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { gzipSync } from 'node:zlib';
import { afterEach, describe, expect, it } from 'vitest';
import { readReplayArchive, readReplayArchiveBytes, readReplayDatabaseBytes } from './replayArchive';

const temporaryDirectories: string[] = [];

afterEach(() => {
  for (const directory of temporaryDirectories.splice(0)) rmSync(directory, { recursive: true, force: true });
});

function crc32(bytes: Buffer): number {
  let crc = 0xffffffff;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit += 1) crc = (crc >>> 1) ^ (0xedb88320 & -(crc & 1));
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function zip(files: Record<string, Buffer>): Buffer {
  const locals: Buffer[] = [];
  const central: Buffer[] = [];
  let localOffset = 0;
  for (const [name, contents] of Object.entries(files)) {
    const nameBytes = Buffer.from(name, 'utf8');
    const crc = crc32(contents);
    const local = Buffer.alloc(30);
    local.writeUInt32LE(0x04034b50, 0);
    local.writeUInt16LE(20, 4);
    local.writeUInt32LE(crc, 14);
    local.writeUInt32LE(contents.length, 18);
    local.writeUInt32LE(contents.length, 22);
    local.writeUInt16LE(nameBytes.length, 26);
    locals.push(local, nameBytes, contents);

    const header = Buffer.alloc(46);
    header.writeUInt32LE(0x02014b50, 0);
    header.writeUInt16LE(20, 4);
    header.writeUInt16LE(20, 6);
    header.writeUInt32LE(crc, 16);
    header.writeUInt32LE(contents.length, 20);
    header.writeUInt32LE(contents.length, 24);
    header.writeUInt16LE(nameBytes.length, 28);
    header.writeUInt32LE(localOffset, 42);
    central.push(header, nameBytes);
    localOffset += local.length + nameBytes.length + contents.length;
  }
  const centralBytes = Buffer.concat(central);
  const end = Buffer.alloc(22);
  end.writeUInt32LE(0x06054b50, 0);
  end.writeUInt16LE(Object.keys(files).length, 8);
  end.writeUInt16LE(Object.keys(files).length, 10);
  end.writeUInt32LE(centralBytes.length, 12);
  end.writeUInt32LE(localOffset, 16);
  return Buffer.concat([...locals, centralBytes, end]);
}

function makeArchive(databaseEntry: string, extra: Record<string, Buffer> = {}): string {
  const directory = mkdtempSync(join(tmpdir(), 'ciel-replay-archive-test-'));
  temporaryDirectories.push(directory);
  const databasePath = join(directory, 'history.sqlite');
  const database = new DatabaseSync(databasePath);
  database.exec(`
    CREATE TABLE song (id TEXT PRIMARY KEY, title TEXT, albumId TEXT, albumName TEXT, thumbnailUrl TEXT, totalPlayTime INTEGER);
    CREATE TABLE artist (id TEXT PRIMARY KEY, name TEXT);
    CREATE TABLE song_artist_map (songId TEXT, artistId TEXT, position INTEGER);
    CREATE TABLE event (songId TEXT, timestamp INTEGER, playTime INTEGER);
  `);
  database.prepare('INSERT INTO song VALUES (?, ?, ?, ?, ?, ?)').run('track-a', 'Track A', 'album-a', 'Album A', 'https://art', 105000);
  database.prepare('INSERT INTO artist VALUES (?, ?)').run('artist-a', 'Artist A');
  database.prepare('INSERT INTO song_artist_map VALUES (?, ?, ?)').run('track-a', 'artist-a', 0);
  database.prepare('INSERT INTO event VALUES (?, ?, ?)').run('track-a', Date.UTC(2024, 0, 10, 3), 30000);
  database.prepare('INSERT INTO event VALUES (?, ?, ?)').run('track-a', Date.UTC(2024, 0, 10, 4), 60000);
  database.prepare('INSERT INTO event VALUES (?, ?, ?)').run('track-a', Date.UTC(2024, 1, 10, 3), 15000);
  database.close();

  const files = { ...extra, [databaseEntry]: readFileSync(databasePath) };
  const path = join(directory, 'backup.zip');
  writeFileSync(path, zip(files));
  return path;
}

describe('replay ZIP imports', () => {
  it('reads month buckets and track details from a Ciel transfer ZIP', () => {
    const path = makeArchive('database/library.db', {
      'manifest.json': Buffer.from(JSON.stringify({ format: 'ciel-transfer', version: 1 })),
    });
    const result = readReplayArchive(path);
    expect(result.app).toBe('ciel');
    expect(result.buckets).toHaveLength(2);
    expect(result.buckets[0]!.tracks[0]).toMatchObject({ id: 'track-a', title: 'Track A', artist: 'Artist A', ms: 90000, plays: 2 });
    expect(result.buckets[0]!.history).toHaveLength(2);
    expect(result.buckets[0]!.history[0]).toMatchObject({ trackId: 'track-a', listenedMs: 30_000 });
    expect(result.buckets[0]!.artists[0]).toMatchObject({ name: 'Artist A', ms: 90000, plays: 2 });
    expect(result.buckets[0]!.albums[0]).toMatchObject({ name: 'Album A', ms: 90000, plays: 2 });
    expect(result.buckets[1]!.tracks[0]).toMatchObject({ id: 'track-a', ms: 15000, plays: 1 });
  });

  it('reads legacy song.db archives and preserves their compatible app tag', () => {
    const path = makeArchive('song.db', {
      'backup.json': Buffer.from('{}'),
      'settings.json': Buffer.from('{}'),
    });
    const result = readReplayArchive(path);
    expect(result.app).toBe('metrolist');
    expect(result.buckets).toHaveLength(2);
    expect(result.buckets[0]!.tracks[0]).toMatchObject({ id: 'track-a', ms: 90000, plays: 2 });
  });

  it('imports Ciel Android .backup ZIPs containing song.db and settings.preferences_pb', () => {
    const path = makeArchive('song.db', { 'settings.preferences_pb': Buffer.from('opaque settings') });
    const result = readReplayArchive(path);
    expect(result.app).toBe('ciel');
    expect(result.buckets[0]!.tracks[0]).toMatchObject({ id: 'track-a', ms: 90000, plays: 2 });
  });

  it('imports Ciel SQLite files named ciel.db inside a ZIP', () => {
    const path = makeArchive('ciel.db');
    const bytes = readFileSync(path);
    const result = readReplayArchiveBytes(bytes);
    expect(result.app).toBe('ciel');
    expect(result.buckets).toHaveLength(2);
  });

  it('imports dated playback_history rows without inventing elapsed time', () => {
    const directory = mkdtempSync(join(tmpdir(), 'ciel-playback-history-test-'));
    temporaryDirectories.push(directory);
    const path = join(directory, 'app_database');
    const database = new DatabaseSync(path);
    database.exec(`
      CREATE TABLE song (id TEXT PRIMARY KEY, title TEXT, artist TEXT, album TEXT, thumbnailUrl TEXT, duration INTEGER);
      CREATE TABLE playback_history (historyId INTEGER PRIMARY KEY, songId TEXT, playedAt INTEGER);
    `);
    database.prepare('INSERT INTO song VALUES (?, ?, ?, ?, ?, ?)').run('history-track', 'History Track', 'History Artist', 'History Album', 'https://art', 245);
    database.prepare('INSERT INTO playback_history VALUES (?, ?, ?)').run(1, 'history-track', Date.UTC(2024, 2, 9, 8));
    database.prepare('INSERT INTO playback_history VALUES (?, ?, ?)').run(2, 'history-track', Date.UTC(2024, 2, 10, 8));
    database.close();

    const result = readReplayDatabaseBytes(readFileSync(path));
    expect(result.buckets).toHaveLength(1);
    expect(result.buckets[0]!.tracks[0]).toMatchObject({
      id: 'history-track', title: 'History Track', ms: 0, plays: 2,
      days: { '2024-03-09': { ms: 0, plays: 1 }, '2024-03-10': { ms: 0, plays: 1 } },
    });
    expect(result.buckets[0]!.history).toHaveLength(2);
    expect(result.buckets[0]!.history[0]).toMatchObject({ trackId: 'history-track', listenedMs: 0 });
  });

  it('preserves month-level play counts from SQLite when no event rows exist', () => {
    const directory = mkdtempSync(join(tmpdir(), 'ciel-playcount-test-'));
    temporaryDirectories.push(directory);
    const path = join(directory, 'song.db');
    const database = new DatabaseSync(path);
    database.exec(`
      CREATE TABLE song (id TEXT PRIMARY KEY, title TEXT, artist TEXT, albumName TEXT, totalPlayTime INTEGER);
      CREATE TABLE playCount (song TEXT, year INTEGER, month INTEGER, count INTEGER);
    `);
    database.prepare('INSERT INTO song VALUES (?, ?, ?, ?, ?)').run('count-track', 'Count Track', 'Count Artist', 'Count Album', 300000);
    database.prepare('INSERT INTO playCount VALUES (?, ?, ?, ?)').run('count-track', 2022, 11, 7);
    database.close();

    const result = readReplayDatabaseBytes(readFileSync(path));
    expect(result.buckets[0]).toMatchObject({
      month: '2022-11',
      tracks: [{ id: 'count-track', title: 'Count Track', ms: 0, plays: 7 }],
      artists: [{ name: 'Count Artist', ms: 0, plays: 7 }],
      albums: [{ name: 'Count Album', ms: 0, plays: 7 }],
    });
  });

  it('includes only service-history rows not already mirrored into a transfer database', () => {
    const path = makeArchive('database/library.db', {
      'manifest.json': Buffer.from(JSON.stringify({ format: 'ciel-transfer', version: 1 })),
      'files/service_history_netease.json': Buffer.from(JSON.stringify({ entries: [
        { key: 'room-track@1', playedAtMs: Date.UTC(2024, 0, 11), track: { id: 'room-track', title: 'Room Track', artist: 'Artist' }, mirroredToRoom: true },
        { key: 'remote-track@1', playedAtMs: Date.UTC(2024, 0, 11), track: { id: 'remote-track', title: 'Remote Track', artist: 'Artist', durationMs: 250000 }, mirroredToRoom: false },
      ] })),
    });
    const result = readReplayArchive(path);
    const imported = result.buckets.flatMap((bucket) => bucket.tracks);
    expect(imported.find((track) => track.id === 'room-track')).toBeUndefined();
    expect(imported.find((track) => track.id === 'remote-track')).toMatchObject({ ms: 0, plays: 1 });
  });

  it('imports Android monthly gzip files from a Drive archive', () => {
    const backup = {
      version: 1,
      month: '2025-05',
      tracks: [{ id: 'drive-track', title: 'Drive Track', artist: 'Drive Artist', ms: 12_000, plays: 1 }],
      hours: Array.from({ length: 24 }, () => 0),
      days: { 2: 12_000 },
    };
    const result = readReplayArchiveBytes(zip({
      'replay-device-a-2025-05.json.gz': gzipSync(Buffer.from(JSON.stringify(backup))),
    }));
    expect(result.buckets[0]).toMatchObject({ month: '2025-05', tracks: [{ id: 'drive-track', ms: 12_000 }] });
  });
});

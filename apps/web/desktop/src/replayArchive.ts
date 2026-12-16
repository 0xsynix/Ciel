import { mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { inflateRawSync } from 'node:zlib';
import { emptyBucket, mergeBuckets, normalizeStoredBuckets, normalizeUndatedReplay, type DayStats, type NameEntry, type StoredBucket, type TrackEntry, type UndatedReplay } from '@ciel/shared/replay';
import { parseReplayJsonBackup } from './replayFile';

const MAX_ARCHIVE_BYTES = 512 * 1024 * 1024;
const MAX_DATABASE_BYTES = 256 * 1024 * 1024;
const MAX_ZIP_ENTRIES = 8192;
const MAX_TRACKS = 600;
const MAX_NAMES = 400;
const TRANSFER_FORMAT = 'ciel-transfer';
const TRANSFER_VERSION = 1;

function isSupplementalReplayJson(name: string): boolean {
  const base = name.split('/').at(-1) ?? name;
  return /^(?:service_history_[a-z0-9_-]+|listening-profile-log|netease-listen-log|library-cache|(?:daze|ciel)-backup(?:-[0-9-]+)?|replay-[a-z0-9_-]+-\d{4}-(?:0[1-9]|1[0-2]))\.json(?:\.gz)?$/i.test(base);
}

export interface ReplayArchive {
  app: 'ciel' | 'convx' | 'metrolist';
  buckets: StoredBucket[];
  undated?: UndatedReplay[];
  unknownDurationPlays?: number;
}

function crc32(bytes: Buffer): number {
  let crc = 0xffffffff;
  for (const byte of bytes) {
    crc ^= byte;
    for (let bit = 0; bit < 8; bit += 1) crc = (crc >>> 1) ^ (0xedb88320 & -(crc & 1));
  }
  return (crc ^ 0xffffffff) >>> 0;
}

function zipEntries(archive: Buffer, wanted: Set<string>): Map<string, Buffer> {
  const minEnd = Math.max(0, archive.length - 22 - 0xffff);
  let end = -1;
  for (let offset = archive.length - 22; offset >= minEnd; offset -= 1) {
    if (archive.readUInt32LE(offset) !== 0x06054b50) continue;
    const commentLength = archive.readUInt16LE(offset + 20);
    if (offset + 22 + commentLength === archive.length) {
      end = offset;
      break;
    }
  }
  if (end < 0) throw new Error('That ZIP backup is incomplete or invalid');

  const disk = archive.readUInt16LE(end + 4);
  const centralDisk = archive.readUInt16LE(end + 6);
  const diskEntries = archive.readUInt16LE(end + 8);
  const entryCount = archive.readUInt16LE(end + 10);
  const centralSize = archive.readUInt32LE(end + 12);
  const centralOffset = archive.readUInt32LE(end + 16);
  if (disk !== 0 || centralDisk !== 0 || diskEntries !== entryCount || entryCount === 0xffff ||
      centralSize === 0xffffffff || centralOffset === 0xffffffff || entryCount > MAX_ZIP_ENTRIES ||
      centralOffset + centralSize > end) {
    throw new Error('That ZIP backup uses an unsupported or invalid layout');
  }

  const found = new Map<string, Buffer>();
  let offset = centralOffset;
  for (let index = 0; index < entryCount; index += 1) {
    if (offset + 46 > centralOffset + centralSize || archive.readUInt32LE(offset) !== 0x02014b50) {
      throw new Error('That ZIP backup has a damaged directory');
    }
    const flags = archive.readUInt16LE(offset + 8);
    const method = archive.readUInt16LE(offset + 10);
    const crc = archive.readUInt32LE(offset + 16);
    const compressedSize = archive.readUInt32LE(offset + 20);
    const uncompressedSize = archive.readUInt32LE(offset + 24);
    const nameLength = archive.readUInt16LE(offset + 28);
    const extraLength = archive.readUInt16LE(offset + 30);
    const commentLength = archive.readUInt16LE(offset + 32);
    const localOffset = archive.readUInt32LE(offset + 42);
    const headerEnd = offset + 46 + nameLength + extraLength + commentLength;
    if (headerEnd > centralOffset + centralSize) throw new Error('That ZIP backup has a damaged directory');
    const nameBytes = archive.subarray(offset + 46, offset + 46 + nameLength);
    const name = new TextDecoder((flags & 0x800) !== 0 ? 'utf-8' : 'windows-1252', { fatal: true }).decode(nameBytes);
    offset = headerEnd;
    if (!wanted.has(name) && !isSupplementalReplayJson(name)) continue;
    if (found.has(name)) throw new Error(`That ZIP backup contains more than one ${name} file`);
    if ((flags & 1) !== 0) throw new Error('Password protected ZIP backups are not supported');
    if (compressedSize === 0xffffffff || uncompressedSize === 0xffffffff || localOffset === 0xffffffff ||
        uncompressedSize > MAX_DATABASE_BYTES || compressedSize > MAX_ARCHIVE_BYTES) {
      throw new Error(`The ${name} file in that ZIP backup is too large`);
    }
    if (localOffset + 30 > archive.length || archive.readUInt32LE(localOffset) !== 0x04034b50) {
      throw new Error(`The ${name} file in that ZIP backup is damaged`);
    }
    const localNameLength = archive.readUInt16LE(localOffset + 26);
    const localExtraLength = archive.readUInt16LE(localOffset + 28);
    const localFlags = archive.readUInt16LE(localOffset + 6);
    const localMethod = archive.readUInt16LE(localOffset + 8);
    const localName = new TextDecoder('utf-8', { fatal: true }).decode(
      archive.subarray(localOffset + 30, localOffset + 30 + localNameLength),
    );
    if (localName !== name || localMethod !== method || (localFlags & 1) !== (flags & 1)) {
      throw new Error(`The ${name} file in that ZIP backup is damaged`);
    }
    const dataStart = localOffset + 30 + localNameLength + localExtraLength;
    const dataEnd = dataStart + compressedSize;
    if (dataEnd > centralOffset) throw new Error(`The ${name} file in that ZIP backup is incomplete`);
    const compressed = archive.subarray(dataStart, dataEnd);
    let contents: Buffer;
    if (method === 0) contents = Buffer.from(compressed);
    else if (method === 8) {
      try {
        contents = inflateRawSync(compressed, { maxOutputLength: MAX_DATABASE_BYTES });
      } catch {
        throw new Error(`The ${name} file in that ZIP backup could not be decompressed`);
      }
    } else {
      throw new Error(`The ${name} file in that ZIP backup uses an unsupported compression method`);
    }
    if (contents.length !== uncompressedSize || crc32(contents) !== crc) {
      throw new Error(`The ${name} file in that ZIP backup failed its integrity check`);
    }
    found.set(name, contents);
  }
  return found;
}

function stringValue(value: unknown): string | null {
  return typeof value === 'string' && value.trim() ? value : null;
}

function numberValue(value: unknown): number {
  if (typeof value === 'number') return Number.isFinite(value) ? value : 0;
  if (typeof value === 'bigint') return Number(value);
  return 0;
}

function dateParts(value: unknown): { month: string; date: string; day: number; hour: number; at: number } | null {
  let at: number;
  if (typeof value === 'bigint' || typeof value === 'number') {
    at = numberValue(value);
    if (at > 0 && at < 100_000_000_000) at *= 1000;
  } else if (typeof value === 'string' && value.trim()) {
    const asNumber = Number(value);
    at = Number.isFinite(asNumber) && asNumber > 0 ? asNumber : Date.parse(value.includes('T') ? value : value.replace(' ', 'T'));
    if (at > 0 && at < 100_000_000_000) at *= 1000;
  } else return null;
  if (!Number.isFinite(at) || at <= 0) return null;
  // The supplied Room databases store LocalDateTime as UTC epoch milliseconds.
  // Reading UTC keeps their original calendar date stable on a desktop in a
  // different time zone.
  const date = new Date(at);
  const year = date.getUTCFullYear();
  if (year < 1900 || year > new Date().getFullYear() + 1) return null;
  const pad = (part: number) => String(part).padStart(2, '0');
  const month = `${year}-${pad(date.getUTCMonth() + 1)}`;
  return { month, date: `${month}-${pad(date.getUTCDate())}`, day: date.getUTCDate(), hour: date.getUTCHours(), at };
}

function addDay(target: Record<string, DayStats>, day: string, ms: number): void {
  const current = target[day] ??= { ms: 0, plays: 0 };
  current.ms += ms;
  current.plays += 1;
}

function addEntity(rows: NameEntry[], name: string, data: { id?: string | null; art?: string | null; sub?: string | null }, day: string, ms: number): void {
  const normalized = name.trim();
  if (!normalized) return;
  let row = rows.find((entry) => (data.id && entry.id === data.id) || entry.name.toLocaleLowerCase() === normalized.toLocaleLowerCase());
  if (!row) {
    row = { name: normalized, id: data.id ?? null, art: data.art ?? null, sub: data.sub ?? null, ms: 0, plays: 0, key: null, days: {} };
    rows.push(row);
  }
  row.ms += ms;
  row.plays += 1;
  row.id ??= data.id ?? null;
  row.art ??= data.art ?? null;
  addDay(row.days, day, ms);
  rows.sort((a, b) => b.ms - a.ms);
  if (rows.length > MAX_NAMES) rows.length = MAX_NAMES;
}

function openDatabase(bytes: Buffer): { db: DatabaseSync; directory: string } {
  const directory = mkdtempSync(join(tmpdir(), 'ciel-replay-import-'));
  const path = join(directory, 'history.sqlite');
  try {
    writeFileSync(path, bytes, { flag: 'wx' });
    const db = new DatabaseSync(path, { readOnly: true });
    db.exec('PRAGMA query_only=ON');
    return { db, directory };
  } catch (error) {
    rmSync(directory, { recursive: true, force: true });
    throw error;
  }
}

function readEventDatabase(db: DatabaseSync): StoredBucket[] {
    const tables = new Set((db.prepare("SELECT name FROM sqlite_master WHERE type='table'").all() as { name: string }[]).map((row) => row.name));
    if (!tables.has('event') || !tables.has('song')) throw new Error('That archive has no Ciel listening history');
    const columns = (table: string) => new Set((db!.prepare(`PRAGMA table_info(${table})`).all() as { name: string }[]).map((row) => row.name));
    const eventColumns = columns('event');
    const songColumns = columns('song');
    for (const name of ['songId', 'timestamp']) {
      if (!eventColumns.has(name)) throw new Error('That archive has an unsupported listening database');
    }
    if (!songColumns.has('id')) throw new Error('That archive has an unsupported music database');

    const songField = (column: string, alias: string) =>
      songColumns.has(column) ? `s."${column}" AS "${alias}"` : `NULL AS "${alias}"`;
    const statement = db.prepare(`
      SELECT e."songId" AS "songId", e."timestamp" AS "timestamp", ${eventColumns.has('playTime') ? 'e."playTime"' : '0'} AS "playTime",
        ${songField('title', 'title')}, ${songField('albumId', 'albumId')}, ${songField('albumName', 'albumName')},
        ${songField('thumbnailUrl', 'thumbnailUrl')}
      FROM event e JOIN song s ON s.id = e.songId
      ORDER BY e.timestamp
    `);
    const artists = new Map<string, { id: string | null; name: string }[]>();
    if (tables.has('song_artist_map') && tables.has('artist')) {
      const mapColumns = columns('song_artist_map');
      const artistColumns = columns('artist');
      if (mapColumns.has('songId') && mapColumns.has('artistId') && artistColumns.has('id') && artistColumns.has('name')) {
        const order = mapColumns.has('position') ? ' ORDER BY sam.position' : '';
        for (const row of db.prepare(`
          SELECT sam.songId AS songId, sam.artistId AS artistId, a.name AS name
          FROM song_artist_map sam JOIN artist a ON a.id = sam.artistId${order}
        `).all() as { songId: string; artistId: string; name: string }[]) {
          if (typeof row.songId !== 'string' || typeof row.name !== 'string') continue;
          const credits = artists.get(row.songId) ?? [];
          credits.push({ id: row.artistId || null, name: row.name });
          artists.set(row.songId, credits);
        }
      }
    }

    const buckets = new Map<string, StoredBucket>();
    const tracksByMonth = new Map<string, Map<string, TrackEntry>>();
    let historyOrdinal = 0;
    for (const row of statement.iterate() as Iterable<{
      songId: string;
      timestamp: unknown;
      playTime: unknown;
      title: unknown;
      albumId: unknown;
      albumName: unknown;
      thumbnailUrl: unknown;
    }>) {
      const id = stringValue(row.songId);
      const time = dateParts(row.timestamp);
      if (!id || !time) continue;
      const listenedMs = Math.max(0, numberValue(row.playTime));
      const credits = artists.get(id) ?? [];
      const leadArtist = credits[0] ?? null;
      const artistName = credits.map((artist) => artist.name).join(' & ');
      const title = stringValue(row.title) ?? id;
      const album = stringValue(row.albumName);
      const albumId = stringValue(row.albumId);
      const art = stringValue(row.thumbnailUrl);
      const ordinal = historyOrdinal++;
      const bucket = buckets.get(time.month) ?? emptyBucket(time.month);
      buckets.set(time.month, bucket);
      const trackRows = tracksByMonth.get(time.month) ?? new Map<string, TrackEntry>();
      tracksByMonth.set(time.month, trackRows);
      let track = trackRows.get(id);
      if (!track) {
        track = {
          id,
          title,
          artist: artistName,
          album,
          albumId,
          artistId: leadArtist?.id ?? null,
          art,
          ms: 0,
          plays: 0,
          last: 0,
          days: {},
          podcast: false,
        };
        trackRows.set(id, track);
      } else {
        track.album ??= album;
        track.albumId ??= albumId;
        track.artistId ??= leadArtist?.id ?? null;
        track.art ??= art;
        if (!track.artist && artistName) track.artist = artistName;
      }
      track.ms += listenedMs;
      track.plays += 1;
      track.last = Math.max(track.last, time.at);
      addDay(track.days, time.date, listenedMs);
      bucket.hours[time.hour] = (bucket.hours[time.hour] ?? 0) + listenedMs;
      bucket.days[String(time.day)] = (bucket.days[String(time.day)] ?? 0) + listenedMs;
      addDay(bucket.trackDays ??= {}, time.date, listenedMs);

      const lead = leadArtist?.name ?? artistName.split(/\s*,\s*|\s+&\s+|\s+x\s+|\s+feat\.?\s+|\s+ft\.?\s+|\s+featuring\s+/i, 1)[0];
      if (lead) {
        addEntity(bucket.artists, lead, { id: leadArtist?.id, art }, time.date, listenedMs);
        addDay(bucket.artistDays ??= {}, time.date, listenedMs);
      }
      if (album) {
        addEntity(bucket.albums, album, { id: albumId, art, sub: artistName }, time.date, listenedMs);
        addDay(bucket.albumDays ??= {}, time.date, listenedMs);
      }
      bucket.history.push({
        id: `sqlite:${id}:${time.at}:${ordinal}`,
        trackId: id,
        title,
        artist: artistName,
        album,
        albumId,
        artistId: leadArtist?.id ?? null,
        art,
        startedAt: time.at,
        listenedMs,
        countedAsPlay: true,
        podcast: false,
      });
    }

    for (const bucket of buckets.values()) {
      bucket.tracks = [...(tracksByMonth.get(bucket.month)?.values() ?? [])];
      bucket.tracks.sort((a, b) => b.ms - a.ms);
      if (bucket.tracks.length > MAX_TRACKS) bucket.tracks.length = MAX_TRACKS;
    }
    // The old ConvX and Metrolist archive format kept undated song totals as
    // well as event rows. Dated events are portable; an undated total cannot
    // safely be assigned to a month, so it is intentionally not fabricated.
    return normalizeStoredBuckets([...buckets.values()]);
}

function readPlaybackHistoryDatabase(db: DatabaseSync): StoredBucket[] {
  const tables = new Set((db.prepare("SELECT name FROM sqlite_master WHERE type='table'").all() as { name: string }[]).map((row) => row.name));
  if (!tables.has('playback_history') || !tables.has('song')) throw new Error('That archive has no supported listening history');
  const columns = (table: string) => new Set((db.prepare(`PRAGMA table_info(${table})`).all() as { name: string }[]).map((row) => row.name));
  const historyColumns = columns('playback_history');
  const songColumns = columns('song');
  const historyTime = ['playedAt', 'timestamp', 'playedAtMs'].find((name) => historyColumns.has(name));
  if (!historyColumns.has('songId') || !historyTime || !songColumns.has('id')) {
    throw new Error('That archive has an unsupported playback history database');
  }
  const songField = (column: string, alias: string) =>
    songColumns.has(column) ? `s."${column}" AS "${alias}"` : `NULL AS "${alias}"`;
  const statement = db.prepare(`
    SELECT h."songId" AS "songId", h."${historyTime}" AS "playedAt",
      ${songField('title', 'title')}, ${songField('artist', 'artist')},
      ${songField('album', 'album')}, ${songField('thumbnailUrl', 'thumbnailUrl')}
    FROM playback_history h JOIN song s ON s.id = h.songId
    ORDER BY h."${historyTime}"
  `);
  const buckets = new Map<string, StoredBucket>();
  const tracksByMonth = new Map<string, Map<string, TrackEntry>>();
    let historyOrdinal = 0;
  for (const row of statement.iterate() as Iterable<{
    songId: unknown; playedAt: unknown; title: unknown; artist: unknown; album: unknown; thumbnailUrl: unknown;
  }>) {
    const id = stringValue(row.songId);
    const time = dateParts(row.playedAt);
    if (!id || !time) continue;
      const ordinal = historyOrdinal++;
      const title = stringValue(row.title) ?? id;
      const artist = stringValue(row.artist) ?? '';
      const album = stringValue(row.album);
      const art = stringValue(row.thumbnailUrl);
    const bucket = buckets.get(time.month) ?? emptyBucket(time.month);
    buckets.set(time.month, bucket);
    const monthTracks = tracksByMonth.get(time.month) ?? new Map<string, TrackEntry>();
    tracksByMonth.set(time.month, monthTracks);
    let track = monthTracks.get(id);
    if (!track) {
      track = {
        id,
        title,
        artist,
        album,
        albumId: null,
        artistId: null,
        art,
        ms: 0,
        plays: 0,
        last: 0,
        days: {},
        podcast: false,
      };
      monthTracks.set(id, track);
    }
    track.plays += 1;
    track.last = Math.max(track.last, time.at);
    addDay(track.days, time.date, 0);
    addDay(bucket.trackDays ??= {}, time.date, 0);
      bucket.history.push({
        id: `room:${id}:${time.at}:${ordinal}`,
        trackId: id,
        title,
        artist,
        album,
        albumId: null,
        artistId: null,
        art,
        startedAt: time.at,
        listenedMs: 0,
        countedAsPlay: true,
        podcast: false,
      });
    if (track.artist) {
      addEntity(bucket.artists, track.artist, { art: track.art }, time.date, 0);
      addDay(bucket.artistDays ??= {}, time.date, 0);
    }
    if (track.album) {
      addEntity(bucket.albums, track.album, { art: track.art, sub: track.artist }, time.date, 0);
      addDay(bucket.albumDays ??= {}, time.date, 0);
    }
  }
  for (const bucket of buckets.values()) {
    bucket.tracks = [...(tracksByMonth.get(bucket.month)?.values() ?? [])];
    bucket.tracks.sort((a, b) => b.plays - a.plays || b.last - a.last);
    if (bucket.tracks.length > MAX_TRACKS) bucket.tracks.length = MAX_TRACKS;
  }
  return normalizeStoredBuckets([...buckets.values()]);
}

function addAggregateName(rows: NameEntry[], name: string, sub: string, art: string | null, plays: number): void {
  if (!name || plays <= 0) return;
  let row = rows.find((entry) => entry.name.toLocaleLowerCase() === name.toLocaleLowerCase());
  if (!row) {
    row = { name, sub: sub || null, art, id: null, ms: 0, plays: 0, key: null, days: {} };
    rows.push(row);
  }
  row.plays += plays;
  row.art ??= art;
  row.sub ??= sub || null;
  rows.sort((a, b) => b.plays - a.plays);
  if (rows.length > MAX_NAMES) rows.length = MAX_NAMES;
}

function readMonthlyPlayCountDatabase(db: DatabaseSync): StoredBucket[] {
  const tables = new Set((db.prepare("SELECT name FROM sqlite_master WHERE type='table'").all() as { name: string }[]).map((row) => row.name));
  if (!tables.has('song')) throw new Error('That archive has no supported listening history');
  const table = tables.has('playCount') ? 'playCount' : tables.has('play_count') ? 'play_count' : null;
  if (!table) throw new Error('That archive has no supported listening history');
  const columns = (name: string) => new Set((db.prepare(`PRAGMA table_info(${name})`).all() as { name: string }[]).map((row) => row.name));
  const playColumns = columns(table);
  const songColumns = columns('song');
  const songReference = ['song', 'songId', 'song_id'].find((name) => playColumns.has(name));
  for (const required of [songReference, 'year', 'month', 'count']) {
    if (!required || !playColumns.has(required)) throw new Error('That archive has an unsupported monthly play-count database');
  }
  const songField = (column: string, alias: string) =>
    songColumns.has(column) ? `s."${column}" AS "${alias}"` : `NULL AS "${alias}"`;
  const rows = db.prepare(`
    SELECT p."${songReference}" AS "songId", p."year" AS "year", p."month" AS "month", p."count" AS "count",
      ${songField('title', 'title')}, ${songField('artist', 'artist')}, ${songField('albumId', 'albumId')},
      ${songField('albumName', 'albumName')}, ${songField('thumbnailUrl', 'thumbnailUrl')}
    FROM "${table}" p JOIN song s ON s.id = p."${songReference}"
  `);
  const buckets = new Map<string, StoredBucket>();
  const tracksByMonth = new Map<string, Map<string, TrackEntry>>();
  for (const row of rows.iterate() as Iterable<{
    songId: unknown; year: unknown; month: unknown; count: unknown; title: unknown; artist: unknown;
    albumId: unknown; albumName: unknown; thumbnailUrl: unknown;
  }>) {
    const id = stringValue(row.songId);
    const year = Number(row.year);
    const monthNumber = Number(row.month);
    const count = Math.max(0, Math.floor(numberValue(row.count)));
    if (!id || !Number.isInteger(year) || year < 1900 || year > new Date().getFullYear() + 1 ||
        !Number.isInteger(monthNumber) || monthNumber < 1 || monthNumber > 12 || count <= 0) continue;
    const month = `${year}-${String(monthNumber).padStart(2, '0')}`;
    const bucket = buckets.get(month) ?? emptyBucket(month);
    buckets.set(month, bucket);
    const monthTracks = tracksByMonth.get(month) ?? new Map<string, TrackEntry>();
    tracksByMonth.set(month, monthTracks);
    let track = monthTracks.get(id);
    if (!track) {
      track = {
        id,
        title: stringValue(row.title) ?? id,
        artist: stringValue(row.artist) ?? '',
        album: stringValue(row.albumName),
        albumId: stringValue(row.albumId),
        artistId: null,
        art: stringValue(row.thumbnailUrl),
        ms: 0,
        plays: 0,
        last: 0,
        days: {},
        podcast: false,
      };
      monthTracks.set(id, track);
    }
    track.plays += count;
    const leadArtist = track.artist.split(/\s*,\s*|\s+&\s+|\s+x\s+|\s+feat\.?\s+|\s+ft\.?\s+|\s+featuring\s+/i, 1)[0]?.trim() ?? '';
    if (leadArtist) addAggregateName(bucket.artists, leadArtist, '', track.art, count);
    if (track.album) addAggregateName(bucket.albums, track.album, track.artist, track.art, count);
  }
  for (const bucket of buckets.values()) {
    bucket.tracks = [...(tracksByMonth.get(bucket.month)?.values() ?? [])];
    bucket.tracks.sort((a, b) => b.plays - a.plays);
    if (bucket.tracks.length > MAX_TRACKS) bucket.tracks.length = MAX_TRACKS;
  }
  return normalizeStoredBuckets([...buckets.values()]);
}

function readDatabase(bytes: Buffer): StoredBucket[] {
  const opened = openDatabase(bytes);
  try {
    const tables = new Set((opened.db.prepare("SELECT name FROM sqlite_master WHERE type='table'").all() as { name: string }[]).map((row) => row.name));
    if (tables.has('event') && tables.has('song')) {
      const events = readEventDatabase(opened.db);
      if (events.length) return events;
    }
    if (tables.has('playback_history') && tables.has('song')) return readPlaybackHistoryDatabase(opened.db);
    if (tables.has('song') && (tables.has('playCount') || tables.has('play_count'))) return readMonthlyPlayCountDatabase(opened.db);
    throw new Error('That archive has no supported listening history');
  } finally {
    opened.db.close();
    rmSync(opened.directory, { recursive: true, force: true });
  }
}

export function readReplayDatabaseBytes(database: Buffer): ReplayArchive {
  if (database.length < 16 || database.length > MAX_DATABASE_BYTES || database.subarray(0, 16).toString('binary') !== 'SQLite format 3\u0000') {
    throw new Error('That file is not a supported SQLite listening database');
  }
  return { app: 'ciel', buckets: readDatabase(database) };
}

export function readReplayArchive(path: string): ReplayArchive {
  return readReplayArchiveBytes(readFileSync(path));
}

export function readReplayArchiveBytes(archive: Buffer): ReplayArchive {
  if (archive.length < 22 || archive.length > MAX_ARCHIVE_BYTES) throw new Error('That ZIP backup must be between 22 bytes and 512 MB');
  const files = zipEntries(archive, new Set([
    'manifest.json', 'database/library.db', 'ciel.db', 'song.db', 'app_database',
    'backup.json', 'settings.json', 'settings.preferences_pb',
  ]));
  const supplemental = [...files.entries()].filter(([name]) => isSupplementalReplayJson(name));
  const withSupplemental = (app: ReplayArchive['app'], buckets: StoredBucket[], includeRoomMirrored: boolean): ReplayArchive => {
    let combined = buckets;
    let undated: UndatedReplay[] = [];
    for (const [name, bytes] of supplemental) {
      const baseName = (name.split('/').at(-1) ?? name).toLowerCase();
      const parsed = parseReplayJsonBackup(bytes, baseName.endsWith('.gz'), { includeRoomMirrored });
      combined = mergeBuckets([...combined, ...parsed.buckets]);
      undated = normalizeUndatedReplay([...undated, ...(parsed.file.undated ?? [])]);
    }
    if (!combined.length && !undated.length) throw new Error('That ZIP backup contains no importable listening history');
    return {
      app,
      buckets: combined,
      ...(undated.length ? { undated } : {}),
      unknownDurationPlays: combined.reduce((total, bucket) => total + bucket.tracks.reduce((count, track) => count + (track.ms === 0 ? track.plays : 0), 0), 0)
        + undated.reduce((total, archive) => total + archive.tracks.reduce((count, track) => count + (track.ms === null || track.ms === 0 ? track.plays : 0), 0), 0),
    };
  };
  const library = files.get('database/library.db');
  if (library) {
    let manifest: { format?: unknown; version?: unknown };
    try {
      manifest = JSON.parse(files.get('manifest.json')?.toString('utf8') ?? '{}') as typeof manifest;
    } catch {
      throw new Error('That Ciel transfer ZIP has an invalid manifest');
    }
    if (manifest.format !== TRANSFER_FORMAT || !Number.isInteger(manifest.version) || Number(manifest.version) < 1 || Number(manifest.version) > TRANSFER_VERSION) {
      throw new Error('That Ciel transfer ZIP uses an unsupported format version');
    }
    return withSupplemental('ciel', readDatabase(library), false);
  }
  const cielDatabase = files.get('ciel.db');
  if (cielDatabase) return withSupplemental('ciel', readDatabase(cielDatabase), false);
  const appDatabase = files.get('app_database');
  if (appDatabase) return withSupplemental('ciel', readDatabase(appDatabase), false);
  const songDatabase = files.get('song.db');
  if (!songDatabase) {
    if (!supplemental.length) throw new Error('That ZIP backup has no supported listening database');
    return withSupplemental('ciel', [], true);
  }
  const app = files.has('backup.json') && files.has('settings.json')
    ? 'metrolist'
    : files.has('settings.preferences_pb') ? 'ciel' : 'convx';
  return withSupplemental(app, readDatabase(songDatabase), false);
}

import { gunzipSync } from 'node:zlib';
import {
  emptyBucket,
  normalizeUndatedReplay,
  parseCielBackup,
  type CielBackup,
  type DayStats,
  type ListeningEntry,
  type NameEntry,
  type StoredBucket,
  type TrackEntry,
  type UndatedReplay,
  type UndatedReplayTrack,
} from '@ciel/shared/replay';

const MAX_BACKUP_BYTES = 100 * 1024 * 1024;

type ParsedBackup = { file: CielBackup; buckets: StoredBucket[]; unknownDurationPlays: number };

function object(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
    ? value as Record<string, unknown>
    : null;
}

function string(value: unknown): string | null {
  return typeof value === 'string' && value.trim() ? value.trim().slice(0, 4096) : null;
}

function artistName(row: Record<string, unknown> | null): string {
  if (!row) return '';
  const direct = string(row.artist);
  if (direct) return direct;
  const values = Array.isArray(row.artists) ? row.artists : Array.isArray(row.artist) ? row.artist : [];
  return values.map((value) => string(object(value)?.name) ?? string(value)).filter((value): value is string => value !== null).join(', ');
}

function albumName(row: Record<string, unknown> | null): string | null {
  if (!row) return null;
  return string(row.album) ?? string(object(row.album)?.title);
}

function artwork(row: Record<string, unknown> | null): string | null {
  if (!row) return null;
  return string(row.art) ?? string(row.artwork) ?? string(row.artworkUrl) ?? string(row.animatedArtworkUrl)
    ?? string(row.animatedArtworkVerticalUrl) ?? string(row.cover) ?? string(row.thumbnailUrl);
}

function number(value: unknown): number | null {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (typeof value === 'string' && value.trim()) {
    const parsed = Number(value);
    if (Number.isFinite(parsed)) return parsed;
  }
  return null;
}

function timestamp(value: unknown): number | null {
  const numeric = number(value);
  const at = numeric !== null ? (numeric > 0 && numeric < 100_000_000_000 ? numeric * 1000 : numeric)
    : typeof value === 'string' ? Date.parse(value) : NaN;
  return Number.isFinite(at) && at > 0 && at < 253_402_300_800_000 ? at : null;
}

function parts(at: number) {
  const date = new Date(at);
  const pad = (value: number) => String(value).padStart(2, '0');
  const month = `${date.getFullYear()}-${pad(date.getMonth() + 1)}`;
  return { month, date: `${month}-${pad(date.getDate())}`, day: date.getDate(), hour: date.getHours() };
}

function addDay(target: Record<string, DayStats>, date: string, ms: number, plays: number): void {
  const row = target[date] ??= { ms: 0, plays: 0 };
  row.ms += ms;
  row.plays += plays;
}

function addName(rows: NameEntry[], name: string, artist: string, art: string | null, date: string, ms: number): void {
  if (!name) return;
  let row = rows.find((item) => item.name.toLocaleLowerCase() === name.toLocaleLowerCase());
  if (!row) {
    row = { name, sub: artist || null, art, id: null, ms: 0, plays: 0, key: null, days: {} };
    rows.push(row);
  }
  row.ms += ms;
  row.plays += 1;
  row.art ??= art;
  addDay(row.days, date, ms, 1);
  rows.sort((a, b) => b.ms - a.ms || b.plays - a.plays);
  if (rows.length > 400) rows.length = 400;
}

function recordPlay(
  months: Map<string, StoredBucket>,
  values: { id: string; title: string; artist: string; album: string | null; art: string | null; at: number; ms: number; eventId: string },
): void {
  const { month, date, day, hour } = parts(values.at);
  const bucket = months.get(month) ?? emptyBucket(month);
  months.set(month, bucket);
  let track = bucket.tracks.find((item) => item.id === values.id);
  if (!track) {
    track = {
      id: values.id,
      title: values.title || values.id,
      artist: values.artist,
      album: values.album,
      albumId: null,
      artistId: null,
      art: values.art,
      ms: 0,
      plays: 0,
      last: 0,
      days: {},
      podcast: false,
    };
    bucket.tracks.push(track);
  } else {
    track.title ||= values.title;
    track.artist ||= values.artist;
    track.album ??= values.album;
    track.art ??= values.art;
  }
  track.ms += values.ms;
  track.plays += 1;
  track.last = Math.max(track.last, values.at);
  addDay(track.days, date, values.ms, 1);
  addDay(bucket.trackDays ??= {}, date, values.ms, 1);
  bucket.hours[hour] = (bucket.hours[hour] ?? 0) + values.ms;
  bucket.days[String(day)] = (bucket.days[String(day)] ?? 0) + values.ms;
  if (values.artist) {
    addName(bucket.artists, values.artist.split(/\s*,\s*|\s+&\s+|\s+x\s+|\s+feat\.?\s+|\s+ft\.?\s+|\s+featuring\s+/i, 1)[0]!.trim(), '', values.art, date, values.ms);
    addDay(bucket.artistDays ??= {}, date, values.ms, 1);
  }
  if (values.album) {
    addName(bucket.albums, values.album, values.artist, values.art, date, values.ms);
    addDay(bucket.albumDays ??= {}, date, values.ms, 1);
  }
  const historyEntry: ListeningEntry = {
    id: values.eventId.slice(0, 256),
    trackId: values.id.slice(0, 256),
    title: values.title || values.id,
    artist: values.artist,
    album: values.album,
    albumId: null,
    artistId: null,
    art: values.art,
    startedAt: values.at,
    listenedMs: values.ms,
    countedAsPlay: true,
    podcast: false,
  };
  bucket.history.push(historyEntry);
  if (bucket.history.length > 50_000) bucket.history.splice(0, bucket.history.length - 50_000);
  bucket.tracks.sort((a, b) => b.ms - a.ms || b.plays - a.plays || b.last - a.last);
  if (bucket.tracks.length > 600) bucket.tracks.length = 600;
}

function buildFile(app: string, buckets: StoredBucket[], undated: UndatedReplay[] = []): ParsedBackup {
  const listening = buckets;
  return {
    file: { app, version: 1, versionName: '', exportedAt: '', settings: {}, listening, ...(undated.length ? { undated } : {}) },
    buckets,
    unknownDurationPlays: buckets.reduce((total, bucket) => total + bucket.tracks.reduce((count, track) => count + (track.ms === 0 ? track.plays : 0), 0), 0)
      + undated.reduce((total, archive) => total + archive.tracks.reduce((count, track) => count + (track.ms === null || track.ms === 0 ? track.plays : 0), 0), 0),
  };
}

function parseEventLog(value: unknown): ParsedBackup | null {
  if (!Array.isArray(value)) return null;
  const months = new Map<string, StoredBucket>();
  const seen = new Set<string>();
  let unknownDurationPlays = 0;
  for (const [index, raw] of value.entries()) {
    const row = object(raw);
    if (!row) continue;
    const at = timestamp(row.timestampMs ?? row.playedAtMs);
    const title = string(row.title);
    const artist = string(row.artist) ?? '';
    if (at === null || !title) continue;
    const songKey = string(row.songKey);
    const songId = number(row.songId);
    const id = songKey ?? (songId !== null && songId > 0 ? `cloud:${Math.floor(songId)}` : `log:${title.toLocaleLowerCase()}\u001f${artist.toLocaleLowerCase()}`);
    const eventId = string(row.id);
    if (eventId && seen.has(eventId)) continue;
    if (eventId) seen.add(eventId);
    const playedSeconds = number(row.playedSec);
    const ms = playedSeconds !== null && playedSeconds > 0 ? Math.round(playedSeconds * 1000) : 0;
    if (ms === 0) unknownDurationPlays += 1;
    recordPlay(months, {
      id,
      title,
      artist,
      album: string(row.album),
      art: string(row.artwork) ?? string(row.artworkUrl),
      at,
      ms,
      eventId: `log:${eventId ?? `${id}:${at}:${index}`}`,
    });
  }
  if (!months.size) return null;
  const buckets = [...months.values()];
  return { ...buildFile('ciel', buckets), unknownDurationPlays };
}

function parseServiceHistory(value: Record<string, unknown>, includeRoomMirrored = true): ParsedBackup | null {
  if (!Array.isArray(value.entries)) return null;
  const months = new Map<string, StoredBucket>();
  const seen = new Set<string>();
  for (const [index, raw] of value.entries.entries()) {
    const row = object(raw);
    const track = object(row?.track);
    if (!row || !track) continue;
    if (!includeRoomMirrored && row.mirroredToRoom === true) continue;
    const at = timestamp(row.playedAtMs ?? track.playedAtMs);
    const title = string(track.title);
    if (at === null || !title) continue;
    const archiveKey = string(row.key);
    if (archiveKey && seen.has(archiveKey)) continue;
    if (archiveKey) seen.add(archiveKey);
    const artist = string(track.artist) ?? '';
    const id = string(track.id) ?? (archiveKey?.split('@')[0] || `service:${title.toLocaleLowerCase()}\u001f${artist.toLocaleLowerCase()}`);
    recordPlay(months, {
      id: id.slice(0, 256),
      title,
      artist,
      album: string(track.album),
      art: string(track.artworkUrl),
      at,
      eventId: `service:${archiveKey ?? `${id}:${at}:${index}`}`,
      // This archive has play events but no elapsed time. durationMs describes
      // the whole track and must not be counted as time actually listened.
      ms: 0,
    });
  }
  if (!months.size) return null;
  return buildFile('ciel', [...months.values()]);
}

function parseLibraryCache(value: Record<string, unknown>): ParsedBackup | null {
  if (value.version !== 1 || !object(value.playCounts)) return null;
  const metadata = new Map<string, Record<string, unknown>>();
  const collect = (raw: unknown) => {
    const container = object(raw);
    const rows = Array.isArray(raw) ? raw : Array.isArray(container?.tracks) ? container.tracks : Array.isArray(container?.songs) ? container.songs : [];
    for (const item of rows) {
      const row = object(item);
      const id = string(row?.id) ?? string(row?.songId) ?? string(row?.videoId);
      if (row && id) metadata.set(id, row);
    }
  };
  collect(value.tracks);
  collect(value.songs);
  collect(value.library);
  collect(value.likedTracks);
  for (const collection of [value.savedAlbums, value.savedPlaylists]) {
    if (!Array.isArray(collection)) continue;
    for (const raw of collection) collect(object(raw)?.tracks);
  }
  const tracks = new Map<string, UndatedReplayTrack>();
  const counts = object(value.playCounts)!;
  for (const [id, rawCount] of Object.entries(counts)) {
    const countObject = object(rawCount);
    const count = number(countObject?.plays ?? countObject?.count ?? rawCount) ?? 0;
    const row = metadata.get(id) ?? countObject;
    tracks.set(id, {
      id,
      title: string(row?.title) ?? id,
      artist: artistName(row),
      album: albumName(row),
      art: artwork(row),
      ms: null,
      last: null,
      plays: Math.max(0, Math.floor(count)),
    });
  }
  const recent = Array.isArray(value.recentlyPlayed) ? value.recentlyPlayed : [];
  for (const raw of recent) {
    const row = object(raw);
    const id = typeof raw === 'string' ? raw : string(row?.id) ?? string(row?.songId) ?? string(row?.videoId);
    if (!id) continue;
    const existing = tracks.get(id);
    const meta = metadata.get(id) ?? row;
    if (existing) {
      existing.title = string(meta?.title) ?? existing.title;
      existing.artist = artistName(meta) || existing.artist;
      existing.album ??= albumName(meta);
      existing.art ??= artwork(meta);
    } else {
      tracks.set(id, {
        id,
        title: string(meta?.title) ?? id,
        artist: artistName(meta),
        album: albumName(meta),
        art: artwork(meta),
        ms: null,
        last: null,
        plays: 0,
      });
    }
  }
  if (!tracks.size) return null;
  const undated = normalizeUndatedReplay([{ source: 'library-cache', tracks: [...tracks.values()] }]);
  return buildFile('ciel', [], undated);
}

function parsePreferenceCounts(settings: Record<string, CielBackup['settings'][string]>): UndatedReplay[] {
  const tracks = new Map<string, UndatedReplayTrack>();
  for (const [key, pref] of Object.entries(settings)) {
    const match = /^(?:ciel\.library\.)?(count|recent)\.(.+)$/i.exec(key);
    if (!match) continue;
    const id = match[2]!.slice(0, 512);
    const current = tracks.get(id) ?? { id, title: id, artist: '', album: null, art: null, ms: null, last: null, plays: 0 };
    if (match[1]!.toLocaleLowerCase() === 'count') {
      const value = number(pref.value);
      if (value !== null) current.plays = Math.max(current.plays, Math.floor(value));
    } else {
      current.last = timestamp(pref.value);
    }
    tracks.set(id, current);
  }
  return tracks.size ? normalizeUndatedReplay([{ source: 'ciel-library-preferences', tracks: [...tracks.values()] }]) : [];
}

export function parseReplayJsonBackup(bytes: Buffer, gzip = false, options: { includeRoomMirrored?: boolean } = {}): ParsedBackup {
  if (bytes.byteLength > MAX_BACKUP_BYTES) throw new Error('That backup is larger than 100 MB');
  let jsonBytes: Buffer;
  try {
    jsonBytes = gzip ? gunzipSync(bytes, { maxOutputLength: MAX_BACKUP_BYTES }) : bytes;
  } catch {
    throw new Error('That gzip backup is damaged or incomplete');
  }
  if (jsonBytes.byteLength > MAX_BACKUP_BYTES) throw new Error('That backup expands beyond 100 MB');
  try {
    const value: unknown = JSON.parse(jsonBytes.toString('utf8'));
    if (Array.isArray(value)) {
      const parsed = parseEventLog(value);
      if (parsed) return parsed;
      throw new Error('That history list contains no dated track plays');
    }
    const root = object(value);
    if (!root) throw new Error('That file is not a Ciel JSON backup');
    const profile = parseEventLog(Array.isArray(root.entries) ? root.entries : null);
    if (profile && (root.entries as unknown[]).some((item) => object(item)?.songKey !== undefined || object(item)?.playedSec !== undefined)) return profile;
    const service = parseServiceHistory(root, options.includeRoomMirrored ?? true);
    if (service) return service;
    const cache = parseLibraryCache(root);
    if (cache) return cache;
    const parsed = parseCielBackup(value);
    const prefs = parsePreferenceCounts(parsed.file.settings);
    const undated = normalizeUndatedReplay([...(parsed.file.undated ?? []), ...prefs]);
    if (!parsed.buckets.length && !undated.length) throw new Error('That backup contains no importable listening history');
    const file = { ...parsed.file, ...(undated.length ? { undated } : {}) };
    return {
      file,
      buckets: parsed.buckets,
      unknownDurationPlays: parsed.buckets.reduce((total, bucket) => total + bucket.tracks.reduce((count, track) => count + (track.ms === 0 ? track.plays : 0), 0), 0)
        + (file.undated ?? []).reduce((total, archive) => total + archive.tracks.reduce((count, track) => count + (track.ms === null || track.ms === 0 ? track.plays : 0), 0), 0),
    };
  } catch (error) {
    if (error instanceof Error && (error.message.startsWith('That ') || error.message.startsWith('Backup '))) throw error;
    throw new Error('That file is not a supported Ciel JSON or gzip listening backup');
  }
}

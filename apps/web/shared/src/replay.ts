/** Shared with Ciel Android's app-private Replay JSON and Drive month files. */
export interface DayStats {
  ms: number;
  plays: number;
}

export interface TrackEntry {
  id: string;
  title: string;
  artist: string;
  album: string | null;
  albumId: string | null;
  artistId: string | null;
  art: string | null;
  ms: number;
  plays: number;
  last: number;
  days: Record<string, DayStats>;
  podcast: boolean;
}

/** One playback session, retained alongside Replay's monthly aggregates. */
export interface ListeningEntry {
  id: string;
  trackId: string;
  title: string;
  artist: string;
  album: string | null;
  albumId: string | null;
  artistId: string | null;
  art: string | null;
  startedAt: number;
  listenedMs: number;
  countedAsPlay: boolean;
  podcast: boolean;
}

export interface NameEntry {
  name: string;
  sub: string | null;
  art: string | null;
  id: string | null;
  ms: number;
  plays: number;
  key: string | null;
  days: Record<string, DayStats>;
}

export interface StoredBucket {
  version: number;
  month: string;
  tracks: TrackEntry[];
  artists: NameEntry[];
  albums: NameEntry[];
  hours: number[];
  days: Record<string, number>;
  trackDays: Record<string, DayStats> | null;
  artistDays: Record<string, DayStats> | null;
  albumDays: Record<string, DayStats> | null;
  /** Per-session history. Older Replay buckets omit this field. */
  history: ListeningEntry[];
}

export interface PrefValue {
  type: string;
  value?: string | null;
  values?: string[];
}

export interface CielBackup {
  app: string;
  version: number;
  versionName: string;
  exportedAt: string;
  settings: Record<string, PrefValue>;
  listening: StoredBucket[];
  /** Undated aggregates from older source backups; Android readers ignore this extension. */
  undated?: UndatedReplay[];
}

export interface UndatedReplayTrack {
  id: string;
  title: string;
  artist: string;
  album: string | null;
  art: string | null;
  ms: number | null;
  last: number | null;
  plays: number;
}

export interface UndatedReplay {
  source: string;
  tracks: UndatedReplayTrack[];
}

export interface ReplayPeer {
  deviceId: string;
  name: string;
  updatedAt: number;
  months: StoredBucket[];
}

export interface ReplaySnapshot {
  local: StoredBucket[];
  peers: ReplayPeer[];
  undated: UndatedReplay[];
}

export interface ReplayImportResult {
  imported: boolean;
  months: number;
  tracks: number;
  source: string;
  undatedTracks?: number;
  unknownDurationPlays?: number;
  historyEntries?: number;
  error?: string;
}

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;
const MAX_MONTHS = 1800;
const MAX_TRACKS = 600;
const MAX_NAMES = 400;
const MAX_UNDATED_TRACKS = 20_000;
const MAX_HISTORY_ENTRIES = 50_000;

function record(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
    ? value as Record<string, unknown>
    : null;
}

function text(value: unknown, fallback = ''): string {
  return typeof value === 'string' ? value.slice(0, 4096) : fallback;
}

function finite(value: unknown, fallback = 0): number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0 ? value : fallback;
}

function days(value: unknown): Record<string, DayStats> {
  const source = record(value);
  if (!source) return {};
  const result: Record<string, DayStats> = {};
  for (const [key, valueAtDay] of Object.entries(source).slice(0, 400)) {
    const row = record(valueAtDay);
    if (!row) continue;
    result[key.slice(0, 10)] = { ms: finite(row.ms), plays: Math.floor(finite(row.plays)) };
  }
  return result;
}

function nullableText(value: unknown): string | null {
  return typeof value === 'string' && value.length > 0 ? value.slice(0, 4096) : null;
}

export function normalizeUndatedReplay(value: unknown): UndatedReplay[] {
  if (!Array.isArray(value)) return [];
  const grouped = new Map<string, Map<string, UndatedReplayTrack>>();
  for (const item of value.slice(0, 32)) {
    const row = record(item);
    if (!row || !Array.isArray(row.tracks)) continue;
    const source = text(row.source, 'legacy').slice(0, 64);
    const tracks = grouped.get(source) ?? new Map<string, UndatedReplayTrack>();
    grouped.set(source, tracks);
    for (const rawTrack of row.tracks.slice(0, MAX_UNDATED_TRACKS)) {
      const track = record(rawTrack);
      if (!track || typeof track.id !== 'string' || !track.id.trim()) continue;
      const id = track.id.slice(0, 512);
      const ms = typeof track.ms === 'number' && Number.isFinite(track.ms) && track.ms >= 0 ? track.ms : null;
      const last = typeof track.last === 'number' && Number.isFinite(track.last) && track.last > 0 ? track.last : null;
      const plays = Math.floor(finite(track.plays));
      const existing = tracks.get(id);
      if (existing) {
        existing.ms = existing.ms === null || ms === null ? null : existing.ms + ms;
        existing.last = Math.max(existing.last ?? 0, last ?? 0) || null;
        existing.plays += plays;
        existing.title ||= text(track.title);
        existing.artist ||= text(track.artist);
        existing.album ??= nullableText(track.album);
        existing.art ??= nullableText(track.art);
        continue;
      }
      tracks.set(id, {
        id,
        title: text(track.title),
        artist: text(track.artist),
        album: nullableText(track.album),
        art: nullableText(track.art),
        ms,
        last,
        plays,
      });
    }
  }
  return [...grouped.entries()].flatMap(([source, tracks]) => {
    const rows = [...tracks.values()].slice(0, MAX_UNDATED_TRACKS);
    return rows.length ? [{ source, tracks: rows }] : [];
  });
}

function normalizeTrack(value: unknown): TrackEntry | null {
  const row = record(value);
  if (!row || typeof row.id !== 'string' || !row.id.trim()) return null;
  return {
    id: row.id.slice(0, 256),
    title: text(row.title),
    artist: text(row.artist),
    album: nullableText(row.album),
    albumId: nullableText(row.albumId),
    artistId: nullableText(row.artistId),
    art: nullableText(row.art),
    ms: finite(row.ms),
    plays: Math.floor(finite(row.plays)),
    last: finite(row.last),
    days: days(row.days),
    podcast: row.podcast === true,
  };
}

function normalizeName(value: unknown): NameEntry | null {
  const row = record(value);
  if (!row || typeof row.name !== 'string' || !row.name.trim()) return null;
  return {
    name: text(row.name),
    sub: nullableText(row.sub),
    art: nullableText(row.art),
    id: nullableText(row.id),
    ms: finite(row.ms),
    plays: Math.floor(finite(row.plays)),
    key: nullableText(row.key),
    days: days(row.days),
  };
}

function normalizeHistory(value: unknown): ListeningEntry[] {
  if (!Array.isArray(value)) return [];
  const entries = new Map<string, ListeningEntry>();
  for (const raw of value.slice(-MAX_HISTORY_ENTRIES)) {
    const row = record(raw);
    if (!row || typeof row.id !== 'string' || !row.id.trim() || typeof row.trackId !== 'string' || !row.trackId.trim()) continue;
    const startedAt = finite(row.startedAt);
    if (!startedAt) continue;
    const entry: ListeningEntry = {
      id: row.id.slice(0, 256),
      trackId: row.trackId.slice(0, 256),
      title: text(row.title),
      artist: text(row.artist),
      album: nullableText(row.album),
      albumId: nullableText(row.albumId),
      artistId: nullableText(row.artistId),
      art: nullableText(row.art),
      startedAt,
      listenedMs: finite(row.listenedMs),
      countedAsPlay: row.countedAsPlay === true,
      podcast: row.podcast === true,
    };
    const previous = entries.get(entry.id);
    // Backups and synced devices can contain the same session more than once.
    // Listening time is a cumulative snapshot, so keep the most complete copy.
    if (!previous || entry.listenedMs > previous.listenedMs || (entry.listenedMs === previous.listenedMs && entry.countedAsPlay && !previous.countedAsPlay)) {
      entries.set(entry.id, entry);
    }
  }
  return [...entries.values()];
}

/** Validates and fills defaults from Android, daze desktop, and older Replay JSON. */
export function normalizeStoredBuckets(value: unknown): StoredBucket[] {
  if (!Array.isArray(value) || value.length > MAX_MONTHS) throw new Error('Backup has an invalid listening list');
  const buckets = new Map<string, StoredBucket>();
  for (const item of value) {
    const row = record(item);
    const month = typeof row?.month === 'string' ? row.month : '';
    // The older desktop importer had an undated legacy bucket. Keep month files
    // that every Android Replay version can read; the legacy entry stays out.
    if (!MONTH.test(month)) continue;
    const tracks = Array.isArray(row?.tracks)
      ? row.tracks.slice(0, MAX_TRACKS).map(normalizeTrack).filter((x): x is TrackEntry => x !== null)
      : [];
    const artists = Array.isArray(row?.artists)
      ? row.artists.slice(0, MAX_NAMES).map(normalizeName).filter((x): x is NameEntry => x !== null)
      : [];
    const albums = Array.isArray(row?.albums)
      ? row.albums.slice(0, MAX_NAMES).map(normalizeName).filter((x): x is NameEntry => x !== null)
      : [];
    const hourValues = Array.isArray(row?.hours) ? row.hours : [];
    const hours = Array.isArray(row?.hours)
      ? Array.from({ length: 24 }, (_, index) => finite(hourValues[index]))
      : Array.from({ length: 24 }, () => 0);
    const daysValue = record(row?.days) ?? {};
    const dayTotals: Record<string, number> = {};
    for (const [key, amount] of Object.entries(daysValue).slice(0, 31)) {
      const numeric = finite(amount);
      if (numeric > 0) dayTotals[key] = numeric;
    }
    const bucket: StoredBucket = {
      version: Math.max(1, Math.floor(finite(row?.version, 1))),
      month,
      tracks,
      artists,
      albums,
      hours,
      days: dayTotals,
      trackDays: row?.trackDays === undefined || row.trackDays === null ? null : days(row.trackDays),
      artistDays: row?.artistDays === undefined || row.artistDays === null ? null : days(row.artistDays),
      albumDays: row?.albumDays === undefined || row.albumDays === null ? null : days(row.albumDays),
      history: normalizeHistory(row?.history),
    };
    buckets.set(month, buckets.has(month) ? mergeBuckets([buckets.get(month)!, bucket])[0]! : bucket);
  }
  return [...buckets.values()].sort((a, b) => a.month.localeCompare(b.month));
}

const addDayStats = (target: Record<string, DayStats>, source: Record<string, DayStats>) => {
  for (const [day, next] of Object.entries(source)) {
    const current = target[day] ??= { ms: 0, plays: 0 };
    current.ms += next.ms;
    current.plays += next.plays;
  }
};

/** Adds per-device and imported monthly totals without losing track/day detail. */
export function mergeBuckets(all: StoredBucket[]): StoredBucket[] {
  const months = new Map<string, StoredBucket>();
  for (const bucket of all) {
    const current = months.get(bucket.month);
    if (!current) {
      months.set(bucket.month, structuredClone(bucket));
      continue;
    }
    const merged = structuredClone(current);
    const history = new Map(merged.history.map((entry) => [entry.id, entry]));
    for (const entry of bucket.history) {
      const previous = history.get(entry.id);
      if (!previous || entry.listenedMs > previous.listenedMs || (entry.listenedMs === previous.listenedMs && entry.countedAsPlay && !previous.countedAsPlay)) {
        history.set(entry.id, structuredClone(entry));
      }
    }
    const tracks = new Map(merged.tracks.map((entry) => [entry.id, entry]));
    for (const entry of bucket.tracks) {
      const target = tracks.get(entry.id);
      if (!target) tracks.set(entry.id, structuredClone(entry));
      else {
        target.ms += entry.ms;
        target.plays += entry.plays;
        target.last = Math.max(target.last, entry.last);
        target.album ??= entry.album;
        target.albumId ??= entry.albumId;
        target.artistId ??= entry.artistId;
        target.art ??= entry.art;
        target.podcast ||= entry.podcast;
        addDayStats(target.days, entry.days);
      }
    }
    const mergeNames = (left: NameEntry[], right: NameEntry[], album: boolean) => {
      const key = (entry: NameEntry) => album
        ? entry.id ?? `${entry.name.toLocaleLowerCase()}\u001f${(entry.sub ?? '').toLocaleLowerCase()}`
        : entry.name.toLocaleLowerCase();
      const rows = new Map(left.map((entry) => [key(entry), entry]));
      for (const entry of right) {
        const target = rows.get(key(entry));
        if (!target) rows.set(key(entry), structuredClone(entry));
        else {
          target.ms += entry.ms;
          target.plays += entry.plays;
          target.art ??= entry.art;
          target.id ??= entry.id;
          addDayStats(target.days, entry.days);
        }
      }
      return [...rows.values()];
    };
    merged.tracks = [...tracks.values()];
    merged.history = [...history.values()].slice(-MAX_HISTORY_ENTRIES);
    merged.artists = mergeNames(merged.artists, bucket.artists, false);
    merged.albums = mergeNames(merged.albums, bucket.albums, true);
    merged.hours = Array.from({ length: 24 }, (_, i) => (merged.hours[i] ?? 0) + (bucket.hours[i] ?? 0));
    for (const [day, ms] of Object.entries(bucket.days)) merged.days[day] = (merged.days[day] ?? 0) + ms;
    const mergeDays = (left: Record<string, DayStats> | null, right: Record<string, DayStats> | null) => {
      if (left === null && right === null) return null;
      const result = left ?? {};
      addDayStats(result, right ?? {});
      return result;
    };
    merged.trackDays = mergeDays(merged.trackDays, bucket.trackDays);
    merged.artistDays = mergeDays(merged.artistDays, bucket.artistDays);
    merged.albumDays = mergeDays(merged.albumDays, bucket.albumDays);
    months.set(bucket.month, merged);
  }
  return [...months.values()].sort((a, b) => a.month.localeCompare(b.month));
}

const BACKUP_APPS = new Set(['ciel', 'daze', 'aveu', 'bitchord', 'nuvx', 'convx', 'metrolist']);

/** Accepts current Ciel and the compatible JSON backup tags used by supplied desktop snapshots. */
export function parseCielBackup(value: unknown): { file: CielBackup; buckets: StoredBucket[] } {
  const root = record(value);
  if (!root) throw new Error('That file is not a Ciel JSON backup');
  if (typeof root.month === 'string' && Array.isArray(root.tracks)) {
    const buckets = normalizeStoredBuckets([root]);
    const undated = root.month === '__legacy__' ? legacyBuckets([root]) : [];
    return {
      file: { app: 'ciel', version: 1, versionName: '', exportedAt: '', settings: {}, listening: buckets, ...(undated.length ? { undated } : {}) },
      buckets,
    };
  }
  const app = typeof root.app === 'string' ? root.app.toLocaleLowerCase() : '';
  if (app && !BACKUP_APPS.has(app)) throw new Error('That backup is from an unsupported app');
  if (root.version !== undefined && (!Number.isInteger(root.version) || Number(root.version) > 1 || Number(root.version) < 0)) {
    throw new Error('That backup uses a newer or invalid schema');
  }
  const listening = root.listening ?? root.replay;
  const buckets = normalizeStoredBuckets(listening);
  const undated = normalizeUndatedReplay([
    ...(root.undated === undefined ? [] : normalizeUndatedReplay(root.undated)),
    ...legacyBuckets(listening),
  ]);
  const settings = record(root.settings) ?? {};
  return {
    file: {
      app: app || 'ciel',
      version: typeof root.version === 'number' ? root.version : 1,
      versionName: text(root.versionName),
      exportedAt: text(root.exportedAt),
      settings: settings as Record<string, PrefValue>,
      listening: buckets,
      ...(undated.length ? { undated } : {}),
    },
    buckets,
  };
}

function legacyBuckets(value: unknown): UndatedReplay[] {
  if (!Array.isArray(value)) return [];
  const tracks = new Map<string, UndatedReplayTrack>();
  for (const item of value) {
    const bucket = record(item);
    if (bucket?.month !== '__legacy__' || !Array.isArray(bucket.tracks)) continue;
    for (const rawTrack of bucket.tracks) {
      const track = record(rawTrack);
      if (!track || typeof track.id !== 'string' || !track.id.trim()) continue;
      const id = track.id.slice(0, 512);
      const existing = tracks.get(id);
      if (existing) {
        existing.ms = (existing.ms ?? 0) + finite(track.ms);
        existing.plays += Math.floor(finite(track.plays));
      } else {
        tracks.set(id, {
          id,
          title: text(track.title, id),
          artist: text(track.artist),
          album: nullableText(track.album),
          art: nullableText(track.art),
          ms: finite(track.ms),
          last: null,
          plays: Math.floor(finite(track.plays)),
        });
      }
    }
  }
  return tracks.size ? [{ source: 'legacy-replay', tracks: [...tracks.values()] }] : [];
}

export function emptyBucket(month: string): StoredBucket {
  return {
    version: 1,
    month,
    tracks: [],
    artists: [],
    albums: [],
    hours: Array.from({ length: 24 }, () => 0),
    days: {},
    trackDays: {},
    artistDays: {},
    albumDays: {},
    history: [],
  };
}

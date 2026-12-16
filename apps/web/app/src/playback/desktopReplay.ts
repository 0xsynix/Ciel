import { desktop } from '@/desktop';
import { getAudio, onTrackEnded, usePlayer } from '@/state/player';
import { emptyBucket, normalizeStoredBuckets, type DayStats, type ListeningEntry, type NameEntry, type StoredBucket, type TrackEntry } from '@ciel/shared/replay';

const SAMPLE_MS = 5_000;
const MAX_STEP_MS = 8_000;
const FLUSH_MS = 20_000;
const MAX_HISTORY_ENTRIES = 50_000;
const REPLAY_DB = 'ciel-listening-history';
const REPLAY_STORE = 'months';

function openReplayDatabase(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(REPLAY_DB, 1);
    request.onupgradeneeded = () => {
      if (!request.result.objectStoreNames.contains(REPLAY_STORE)) request.result.createObjectStore(REPLAY_STORE, { keyPath: 'month' });
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error('Could not open listening history storage'));
    request.onblocked = () => reject(new Error('Listening history storage is busy in another tab'));
  });
}

async function loadBrowserReplay(): Promise<StoredBucket[]> {
  const db = await openReplayDatabase();
  try {
    return await new Promise((resolve, reject) => {
      const transaction = db.transaction(REPLAY_STORE, 'readonly');
      const request = transaction.objectStore(REPLAY_STORE).getAll();
      request.onsuccess = () => resolve(normalizeStoredBuckets(request.result));
      request.onerror = () => reject(request.error ?? new Error('Could not read listening history'));
      transaction.onabort = () => reject(transaction.error ?? new Error('Could not read listening history'));
    });
  } finally {
    db.close();
  }
}

async function saveBrowserReplay(buckets: StoredBucket[]): Promise<void> {
  if (!buckets.length) return;
  const db = await openReplayDatabase();
  try {
    await new Promise<void>((resolve, reject) => {
      const transaction = db.transaction(REPLAY_STORE, 'readwrite');
      const store = transaction.objectStore(REPLAY_STORE);
      for (const bucket of buckets) store.put(bucket);
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error ?? new Error('Could not save listening history'));
      transaction.onabort = () => reject(transaction.error ?? new Error('Could not save listening history'));
    });
  } finally {
    db.close();
  }
}

function pad(value: number): string {
  return String(value).padStart(2, '0');
}

function dateParts(at: Date) {
  const month = `${at.getFullYear()}-${pad(at.getMonth() + 1)}`;
  const date = `${month}-${pad(at.getDate())}`;
  return { month, date, day: at.getDate(), hour: at.getHours() };
}

function addDay(target: Record<string, DayStats>, day: string, ms: number, plays = 0) {
  const stats = target[day] ??= { ms: 0, plays: 0 };
  stats.ms += ms;
  stats.plays += plays;
}

function addName(rows: NameEntry[], name: string, data: { sub?: string | null; id?: string | null; art?: string | null }, day: string, ms: number, plays: number) {
  const normalized = name.trim();
  if (!normalized) return;
  let row = rows.find((entry) => (data.id && entry.id === data.id) || entry.name.toLocaleLowerCase() === normalized.toLocaleLowerCase());
  if (!row) {
    row = { name: normalized, sub: data.sub ?? null, id: data.id ?? null, art: data.art ?? null, ms: 0, plays: 0, key: null, days: {} };
    rows.push(row);
  }
  row.ms += ms;
  row.plays += plays;
  row.id ??= data.id ?? null;
  row.art ??= data.art ?? null;
  addDay(row.days, day, ms, plays);
  rows.sort((a, b) => b.ms - a.ms);
  if (rows.length > 400) rows.length = 400;
}

/** Stores local listening history in Desktop or the browser using the shared monthly Replay format. */
export function startListeningHistory(): (() => void) | undefined {
  const api = desktop;
  const browserStorageAvailable = typeof indexedDB !== 'undefined';
  if (!api?.replay && !browserStorageAvailable) return;

  let active = true;
  let ready = false;
  let dirty = false;
  let saving = false;
  let lastFlush = 0;
  let heardThisTrack = 0;
  let playCounted = false;
  let current: { id: string; lastAt: number; sessionId: string; startedAt: number; listenedMs: number } | null = null;
  const buckets = new Map<string, StoredBucket>();
  const historyIndexes = new Map<string, { bucket: StoredBucket; index: number }>();
  const dirtyMonths = new Set<string>();

  const flush = (now = false) => {
    if (!ready || !dirty || saving) return;
    dirty = false;
    lastFlush = Date.now();
    const monthsToSave = api?.replay ? null : [...dirtyMonths];
    const snapshot = (monthsToSave ? monthsToSave.map((month) => buckets.get(month)).filter((bucket): bucket is StoredBucket => !!bucket) : [...buckets.values()])
      .sort((a, b) => a.month.localeCompare(b.month));
    dirtyMonths.clear();
    if (now && api?.replay) {
      api.replay!.saveNow(snapshot);
      return;
    }
    saving = true;
    const save = api?.replay ? api.replay.save([...buckets.values()].sort((a, b) => a.month.localeCompare(b.month))) : saveBrowserReplay(snapshot);
    void save
      .catch((error: unknown) => {
        dirty = true;
        for (const bucket of snapshot) dirtyMonths.add(bucket.month);
        console.warn('Ciel: Replay history could not be saved', error);
      })
      .finally(() => { saving = false; });
  };

  const record = (ms: number, countPlay: boolean) => {
    const state = usePlayer.getState();
    const entry = state.queue[state.index]?.track;
    const now = state.nowPlaying;
    if (!now || !entry || !current || !ms) return;
    const at = new Date();
    const { month, date, day, hour } = dateParts(at);
    const bucket = buckets.get(month) ?? emptyBucket(month);
    buckets.set(month, bucket);

    const artist = entry.artists[0]?.name?.trim() || entry.artists.map((item) => item.name).filter(Boolean).join(' & ') || now.artist;
    const artistId = entry.artists[0]?.id ?? null;
    const album = entry.album?.name?.trim() || null;
    const albumId = entry.album?.id ?? null;
    const art = now.artworkUrl || entry.thumbnail || null;
    let track = bucket.tracks.find((item) => item.id === now.videoId);
    if (!track) {
      track = {
        id: now.videoId,
        title: now.title || entry.title,
        artist,
        album,
        albumId,
        artistId,
        art,
        ms: 0,
        plays: 0,
        last: 0,
        days: {},
        podcast: false,
      };
      bucket.tracks.push(track);
    }
    track.ms += ms;
    track.last = at.getTime();
    track.album ??= album;
    track.albumId ??= albumId;
    track.artistId ??= artistId;
    track.art ??= art;
    if (countPlay) track.plays += 1;
    addDay(track.days, date, ms, countPlay ? 1 : 0);

    const leadArtist = artist.split(/\s*,\s*|\s+&\s+|\s+x\s+|\s+feat\.?\s+|\s+ft\.?\s+|\s+featuring\s+/i, 1)[0]?.trim();
    if (leadArtist) {
      addName(bucket.artists, leadArtist, { id: artistId, art }, date, ms, countPlay ? 1 : 0);
      addDay(bucket.artistDays ??= {}, date, ms, countPlay ? 1 : 0);
    }
    if (album) {
      addName(bucket.albums, album, { id: albumId, art, sub: artist }, date, ms, countPlay ? 1 : 0);
      addDay(bucket.albumDays ??= {}, date, ms, countPlay ? 1 : 0);
    }
    bucket.hours[hour] = (bucket.hours[hour] ?? 0) + ms;
    bucket.days[String(day)] = (bucket.days[String(day)] ?? 0) + ms;
    addDay(bucket.trackDays ??= {}, date, ms, countPlay ? 1 : 0);
    dirtyMonths.add(month);
    current.listenedMs += ms;
    const started = new Date(current.startedAt);
    const historyMonth = dateParts(started).month;
    const historyBucket = buckets.get(historyMonth) ?? emptyBucket(historyMonth);
    buckets.set(historyMonth, historyBucket);
    const historyEntry: ListeningEntry = {
      id: current.sessionId,
      trackId: now.videoId,
      title: now.title || entry.title,
      artist,
      album,
      albumId,
      artistId,
      art,
      startedAt: current.startedAt,
      listenedMs: current.listenedMs,
      countedAsPlay: playCounted,
      podcast: false,
    };
    const existing = historyIndexes.get(current.sessionId);
    if (existing) existing.bucket.history[existing.index] = historyEntry;
    else {
      historyBucket.history.push(historyEntry);
      historyIndexes.set(current.sessionId, { bucket: historyBucket, index: historyBucket.history.length - 1 });
      if (historyBucket.history.length > MAX_HISTORY_ENTRIES) {
        historyBucket.history.shift();
        historyIndexes.clear();
        for (const savedBucket of buckets.values()) {
          for (let index = 0; index < savedBucket.history.length; index += 1) {
            historyIndexes.set(savedBucket.history[index]!.id, { bucket: savedBucket, index });
          }
        }
      }
    }
    dirtyMonths.add(historyMonth);
    bucket.tracks.sort((a, b) => b.ms - a.ms);
    if (bucket.tracks.length > 600) bucket.tracks.length = 600;
    dirty = true;
  };

  const sample = () => {
    if (!ready || !active) return;
    const state = usePlayer.getState();
    const nowPlaying = state.nowPlaying;
    const audio = getAudio();
    if (state.status !== 'playing' || !nowPlaying || !audio || (!state.mixing && audio.paused)) {
      current = null;
      heardThisTrack = 0;
      playCounted = false;
      if (dirty && Date.now() - lastFlush >= FLUSH_MS) flush();
      return;
    }
    if (!current || current.id !== nowPlaying.videoId) {
      const startedAt = Date.now();
      current = { id: nowPlaying.videoId, lastAt: startedAt, sessionId: crypto.randomUUID(), startedAt, listenedMs: 0 };
      heardThisTrack = 0;
      playCounted = false;
      return;
    }
    const at = Date.now();
    const ms = Math.max(0, Math.min(MAX_STEP_MS, at - current.lastAt));
    current.lastAt = at;
    if (ms <= 0) return;
    heardThisTrack += ms;
    const durationMs = Math.max(0, nowPlaying.durationSec * 1000);
    const threshold = durationMs > 0 ? Math.max(30_000, Math.min(durationMs / 2, 240_000)) : 30_000;
    const countsAsPlay = !playCounted && heardThisTrack >= threshold;
    if (countsAsPlay) playCounted = true;
    record(ms, countsAsPlay);
    if (dirty && Date.now() - lastFlush >= FLUSH_MS) flush();
  };

  const offEnded = onTrackEnded(() => {
    current = null;
    heardThisTrack = 0;
    playCounted = false;
    flush();
  });
  const offPlayer = usePlayer.subscribe((state, before) => {
    if (state.nowPlaying?.videoId !== before.nowPlaying?.videoId || state.status !== before.status) sample();
  });
  const timer = window.setInterval(sample, SAMPLE_MS);
  const onHide = () => {
    if (document.visibilityState === 'hidden') flush();
  };
  const onUnload = () => flush(true);
  document.addEventListener('visibilitychange', onHide);
  window.addEventListener('beforeunload', onUnload);

  const load = api?.replay ? api.replay.get().then((saved) => saved.local) : loadBrowserReplay();
  void load.then((local) => {
    if (!active) return;
    for (const bucket of local) {
      buckets.set(bucket.month, bucket);
      for (let index = 0; index < bucket.history.length; index += 1) {
        const event = bucket.history[index]!;
        const previous = historyIndexes.get(event.id);
        if (!previous || event.listenedMs > previous.bucket.history[previous.index]!.listenedMs) {
          historyIndexes.set(event.id, { bucket, index });
        }
      }
    }
    ready = true;
    sample();
  }).catch((error: unknown) => {
    console.warn('Ciel: existing Replay history could not be loaded', error);
    if (active) ready = true;
  });

  return () => {
    active = false;
    offEnded();
    offPlayer();
    window.clearInterval(timer);
    document.removeEventListener('visibilitychange', onHide);
    window.removeEventListener('beforeunload', onUnload);
    flush(true);
  };
}

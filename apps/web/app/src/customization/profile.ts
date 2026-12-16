import {
  checkProfile,
  CUSTOMIZATION_FIELDS,
  CUSTOMIZATION_VERSION,
  profileForPush,
  syncAction,
  type CustomizationProfile,
  type Issue,
  type Section,
} from '@ciel/shared/customization';
import { useAppleSettings } from '@/data/apple/motionArt';
import { useArtistSignatureSettings } from '@/data/artistSignature';
import { useSpotifySettings } from '@/data/spotify/canvas';
import { useDiscordOptions } from '@/extension/useDiscord';
import { useLyricsSettings } from '@/lyrics/settings';
import { LYRICS_SOURCES, type LyricsSourceId } from '@/lyrics/sources';
import { setKaraokeLevel, useKaraoke } from '@/playback/karaoke/store';
import { useYoutubePremium } from '@/playback/youtube/premium';
import { useCielAccount, type CielAccountState } from '@/account/cielAccount';
import { usePlayer, type RepeatMode } from '@/state/player';
import { useUi, type ThemePreference } from '@/state/ui';

/**
 * The web app's side of a customization profile: each key this app keeps is
 * read from and written to the store that owns it, so an import takes effect
 * at once. Keys the web app has no setting for are reported, never faked.
 */

interface Binding {
  get: () => unknown;
  set: (value: never) => void;
}

/** Android's LyricsSource names to the web's provider ids; NetEase has no web provider. */
const LYRICS_IDS: Record<string, LyricsSourceId> = {
  LRC_RED: 'lrc-red',
  BINI_LYRICS: 'bini',
  BETTER_LYRICS: 'better-lyrics',
  BETTER_LYRICS_PORTATO: 'better-lyrics-portato',
  LYRICS_PLUS: 'lyrics-plus',
  UNISON: 'unison',
  YOUTUBE_TRANSCRIPT: 'youtube-captions',
  YOUTUBE_MUSIC: 'youtube-music',
  KUGOU: 'kugou',
  LRCLIB: 'lrclib',
  GENIUS: 'genius',
};
const toWebIds = (names: string[]) => names.map((n) => LYRICS_IDS[n]).filter((id): id is LyricsSourceId => !!id);
const toNames = (ids: string[]) => ids.map((id) => Object.keys(LYRICS_IDS).find((n) => LYRICS_IDS[n] === id)).filter((n): n is string => !!n);

/** Android's Player.REPEAT_MODE_* values, by index. */
const REPEAT: RepeatMode[] = ['off', 'one', 'all'];

const discord = (key: 'status' | 'activityType' | 'useDetails' | 'activityName' | 'button1Text' | 'button1Visible' | 'button2Text' | 'button2Visible'): Binding => ({
  get: () => useDiscordOptions.getState().options[key],
  set: (value) => useDiscordOptions.getState().set({ [key]: value }),
});

const BINDINGS: Record<string, Binding> = {
  theme_mode: {
    get: () => useUi.getState().theme.toUpperCase(),
    set: (v: string) => useUi.getState().setTheme(v.toLowerCase() as ThemePreference),
  },
  // Android's one switch covers both of the web's: Spotify Canvas and Apple motion artwork.
  animated_canvas: {
    get: () => useSpotifySettings.getState().canvas && useAppleSettings.getState().motion,
    set: (v: boolean) => {
      useSpotifySettings.getState().setCanvas(v);
      useAppleSettings.getState().setMotion(v);
    },
  },
  show_nerd_stats: { get: () => usePlayer.getState().showNerdStats, set: (v: boolean) => usePlayer.getState().setShowNerdStats(v) },
  crossfade_seconds: { get: () => usePlayer.getState().crossfadeSec, set: (v: number) => usePlayer.getState().setCrossfade(v) },
  shuffle_enabled: {
    get: () => usePlayer.getState().shuffle,
    set: (v: boolean) => {
      if (usePlayer.getState().shuffle !== v) usePlayer.getState().toggleShuffle();
    },
  },
  autoplay: { get: () => usePlayer.getState().autoplay, set: (v: boolean) => usePlayer.getState().setAutoplay(v) },
  repeat_mode: {
    get: () => REPEAT.indexOf(usePlayer.getState().repeat),
    set: (v: number) => {
      // The store only cycles; at most two steps reach any mode.
      for (let i = 0; i < REPEAT.length && usePlayer.getState().repeat !== REPEAT[v]; i++) usePlayer.getState().cycleRepeat();
    },
  },
  prefer_music_only: { get: () => usePlayer.getState().preferMusicOnly, set: (v: boolean) => usePlayer.getState().setPreferMusicOnly(v) },
  youtube_premium_audio: { get: () => useYoutubePremium.getState().enabled, set: (v: boolean) => useYoutubePremium.getState().setEnabled(v) },
  karaoke_vocal_level: { get: () => useKaraoke.getState().level, set: (v: number) => setKaraokeLevel(v) },
  prioritize_syllable_sync: {
    get: () => useLyricsSettings.getState().preferSyllables,
    set: (v: boolean) => useLyricsSettings.getState().setPreferSyllables(v),
  },
  lyrics_sources: {
    get: () => {
      const { disabled } = useLyricsSettings.getState();
      return toNames(LYRICS_SOURCES.map((s) => s.id).filter((id) => !disabled.includes(id)));
    },
    set: (v: string[]) => {
      const on = new Set(toWebIds(v));
      useLyricsSettings.getState().restore({ disabled: LYRICS_SOURCES.map((s) => s.id).filter((id) => !on.has(id)) });
    },
  },
  lyrics_source_order: {
    get: () => toNames(useLyricsSettings.getState().order),
    set: (v: string[]) => useLyricsSettings.getState().restore({ order: toWebIds(v) }),
  },
  signature_api_enabled: {
    get: () => useArtistSignatureSettings.getState().enabled,
    set: (v: boolean) => useArtistSignatureSettings.getState().setEnabled(v),
  },
  signature_api_url: {
    get: () => useArtistSignatureSettings.getState().apiUrl,
    set: (v: string) => useArtistSignatureSettings.getState().setApiUrl(v),
  },
  discord_status: discord('status'),
  discord_activity_type: discord('activityType'),
  discord_use_details: discord('useDetails'),
  discord_activity_name: discord('activityName'),
  discord_button_1_text: discord('button1Text'),
  discord_button_1_visible: discord('button1Visible'),
  discord_button_2_text: discord('button2Text'),
  discord_button_2_visible: discord('button2Visible'),
};

/** The keys the web app keeps; the schema's Web fields, which a test keeps equal to [BINDINGS]. */
export const WEB_KEYS = Object.keys(BINDINGS);

export function exportWebProfile(): CustomizationProfile {
  const raw = Object.fromEntries(WEB_KEYS.map((key) => [key, BINDINGS[key]!.get()]));
  // A web-only value (Discord's "invisible", say) has no place in a profile and is left out.
  return checkProfile({ version: CUSTOMIZATION_VERSION, values: raw }).profile;
}

export interface WebImport {
  profile: CustomizationProfile;
  /** Settings this import would change here. */
  applies: number;
  issues: Issue[];
}

/** Checks a profile from a file or the account; nothing is written. */
export function previewWebProfile(raw: unknown): WebImport {
  const { profile, issues } = checkProfile(raw);
  const elsewhere = Object.keys(profile.values).filter((key) => !(key in BINDINGS));
  return {
    profile,
    applies: Object.entries(profile.values).filter(([key, value]) => changes(key, value)).length,
    issues: [...issues, ...elsewhere.map((key) => ({ key, reason: 'not on this device' }))],
  };
}

/** Whether [value] would change a setting this app keeps; an unchanged one is never re-set (setCrossfade turns Automix off). */
const changes = (key: string, value: unknown) => key in BINDINGS && JSON.stringify(BINDINGS[key]!.get()) !== JSON.stringify(value);

export function applyWebProfile(profile: CustomizationProfile): number {
  let applied = 0;
  for (const [key, value] of Object.entries(profile.values)) {
    if (!changes(key, value)) continue;
    (BINDINGS[key]!.set as (v: unknown) => void)(value);
    applied++;
  }
  return applied;
}

/** Puts one section, or every section when [section] is null, back to the defaults. */
export function resetWebSection(section: Section | null): void {
  const defaults = CUSTOMIZATION_FIELDS.filter((f) => f.key in BINDINGS && (section === null || f.section === section));
  applyWebProfile({ version: CUSTOMIZATION_VERSION, values: Object.fromEntries(defaults.map((f) => [f.key, f.default])) });
}

/** Sections that hold at least one setting this app keeps. */
export const webSections = (): Section[] => [
  ...new Set(CUSTOMIZATION_FIELDS.filter((f) => f.key in BINDINGS).map((f) => f.section)),
];

/**
 * The web has no provider for some lyric sources (NetEase), so its lists leave
 * them out. Pushed as they are, the phone would read that as switched off;
 * this carries them over from the stored copy, each after the entry it followed.
 */
function keepUnmappedLyrics(remote: CustomizationProfile | null, local: CustomizationProfile): CustomizationProfile {
  if (!remote) return local;
  const values = { ...local.values };
  for (const key of ['lyrics_sources', 'lyrics_source_order']) {
    const theirs = remote.values[key];
    const ours = values[key];
    if (!Array.isArray(theirs) || !Array.isArray(ours)) continue;
    const merged = [...(ours as string[])];
    (theirs as string[]).forEach((name, i) => {
      if (name in LYRICS_IDS || merged.includes(name)) return;
      const after = merged.indexOf((theirs as string[])[i - 1] ?? '');
      merged.splice(after + 1, 0, name);
    });
    values[key] = merged;
  }
  return { ...local, values };
}

const SYNC_KEY = 'ciel:profile-sync';
interface SyncState {
  user: string;
  syncedAt: number;
  pushed: string;
}

/**
 * Brings this browser and the account's stored profile in step, by the same
 * rule as the phone. "Edited" here means the exported profile differs from
 * what this browser last pushed or pulled, so no change listener is needed.
 */
export async function syncWebProfile(
  userId: string,
  request: CielAccountState['request'],
): Promise<'pulled' | 'pushed' | 'nothing'> {
  const saved = JSON.parse(localStorage.getItem(SYNC_KEY) ?? 'null') as SyncState | null;
  const local = exportWebProfile();
  const localJson = JSON.stringify(local.values);
  // First sync with this account: what the account already holds wins.
  const state: SyncState = saved?.user === userId ? saved : { user: userId, syncedAt: 0, pushed: localJson };
  const response = await request('/api/me/profile');
  if (!response.ok && response.status !== 204 && response.status !== 404) throw new Error(`HTTP ${response.status}`);
  const stored = response.status === 200 ? { text: await response.text(), at: Number(response.headers.get('X-Ciel-Updated-At') ?? 0) } : null;
  const action = syncAction(localJson !== state.pushed, state.syncedAt, stored?.at ?? null);
  const save = (next: SyncState) => localStorage.setItem(SYNC_KEY, JSON.stringify(next));
  if (action === 'pull' && stored) {
    applyWebProfile(previewWebProfile(stored.text).profile);
    save({ user: state.user, syncedAt: stored.at, pushed: JSON.stringify(exportWebProfile().values) });
    return 'pulled';
  }
  if (action === 'push') {
    const remote = stored ? checkProfile(stored.text).profile : null;
    const body = JSON.stringify(profileForPush(remote, keepUnmappedLyrics(remote, local)));
    const put = await request('/api/me/profile', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body,
    });
    if (!put.ok) throw new Error(`HTTP ${put.status}`);
    const { updated_at } = (await put.json()) as { updated_at: number };
    save({ user: state.user, syncedAt: updated_at, pushed: localJson });
    return 'pushed';
  }
  save(state);
  return 'nothing';
}

/**
 * Keeps this browser in step with the account without anyone opening Settings:
 * once signed in, and whenever the tab is hidden (pushes edits) or shown again
 * (pulls another device's).
 */
export function startWebProfileSync(): void {
  const sync = () => {
    const { session, request } = useCielAccount.getState();
    if (session) void syncWebProfile(session.user.id, request).catch(() => undefined);
  };
  useCielAccount.subscribe((state, before) => {
    if (state.session?.user.id !== before.session?.user.id) sync();
  });
  document.addEventListener('visibilitychange', sync);
  void useCielAccount.getState().load();
}

import { describe, expect, it } from 'vitest';
import { checkProfile, CUSTOMIZATION_FIELDS, CUSTOMIZATION_VERSION, defaultProfile, encodeProfile } from './customization';

const check = (values: Record<string, unknown>) => checkProfile({ version: CUSTOMIZATION_VERSION, values });
const reason = (r: ReturnType<typeof checkProfile>, key: string) => r.issues.find((i) => i.key === key)?.reason;

describe('customization profile', () => {
  it('accepts its own defaults', () => {
    const p = defaultProfile();
    expect(Object.keys(p.values)).toHaveLength(CUSTOMIZATION_FIELDS.length);
    expect(checkProfile(p).issues).toEqual([]);
  });

  it('clamps out-of-range values', () => {
    const r = check({ glass_blur_dp: 400, tv_ui_scale: 0.1, lyrics_offset_ms: -99999, equalizer_bands: [30, -30, 0, 0, 0, 0, 0] });
    expect(r.profile.values.glass_blur_dp).toBe(40);
    expect(r.profile.values.tv_ui_scale).toBe(0.8);
    expect(r.profile.values.lyrics_offset_ms).toBe(-5000);
    expect(r.profile.values.equalizer_bands).toEqual([12, -12, 0, 0, 0, 0, 0]);
    expect(reason(r, 'glass_blur_dp')).toBe('clamped');
  });

  it('drops wrong types, unknown options and excluded keys', () => {
    const r = check({ crossfade_seconds: 'ten', theme_mode: 'NEON', autoplay: 1, lastfm_session_key: 'abc', webdav_url: 'https://x' });
    expect(r.profile.values).toEqual({});
    expect(reason(r, 'crossfade_seconds')).toBe('wrong type');
    expect(reason(r, 'theme_mode')).toBe('unknown option');
    expect(reason(r, 'lastfm_session_key')).toBe('not customizable');
  });

  it('keeps known keys from a newer file and survives broken JSON', () => {
    const r = checkProfile('{"version":99,"values":{"future_key":1,"autoplay":false}}');
    expect(r.profile.values).toEqual({ autoplay: false });
    expect(reason(r, 'future_key')).toBe('unknown setting');
    expect(checkProfile('{not json').issues).toEqual([{ key: '', reason: 'not a profile' }]);
  });

  it('allows only https signature addresses', () => {
    expect(check({ signature_api_url: 'http://x.example' }).profile.values).toEqual({});
    expect(check({ signature_api_url: 'https://x.example' }).profile.values.signature_api_url).toBe('https://x.example');
  });

  it('migrates a v0 file and round-trips', () => {
    const r = checkProfile({ legacy_mesh_gradient: true, tv_refresh_rate: 'AUTO' });
    expect(r.profile.values).toEqual({ player_theme: 'LEGACY', tv_refresh_rate: 'SYSTEM_AUTO' });
    const p = defaultProfile();
    expect(checkProfile(encodeProfile(p))).toEqual({ profile: p, issues: [] });
  });
});

import { profileForPush, syncAction } from './customization';

describe('profile sync rule', () => {
  it('matches ProfileSyncRule', () => {
    expect(syncAction(false, 0, null)).toBe('push');
    expect(syncAction(false, 10, 20)).toBe('pull');
    expect(syncAction(true, 10, 20)).toBe('push');
    expect(syncAction(false, 20, 20)).toBe('nothing');
    const remote = { version: 1, values: { tv_ui_scale: 1.2, theme_mode: 'DARK' } };
    expect(profileForPush(remote, { version: 1, values: { theme_mode: 'LIGHT' } }).values).toEqual({ tv_ui_scale: 1.2, theme_mode: 'LIGHT' });
  });
});

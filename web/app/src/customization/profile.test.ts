// @vitest-environment happy-dom
import { CUSTOMIZATION_FIELDS, CUSTOMIZATION_VERSION } from '@ciel/shared/customization';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { usePlayer } from '@/state/player';
import { useLyricsSettings } from '@/lyrics/settings';
import { applyWebProfile, exportWebProfile, previewWebProfile, resetWebSection, syncWebProfile, WEB_KEYS } from './profile';

describe('web customization profile', () => {
  beforeEach(() => resetWebSection(null));

  it('binds exactly the schema fields marked for web', () => {
    const web = CUSTOMIZATION_FIELDS.filter((f) => f.platforms.includes('Web')).map((f) => f.key);
    expect([...WEB_KEYS].sort()).toEqual([...web].sort());
  });

  it('exports the stores as they are', () => {
    usePlayer.getState().setCrossfade(6);
    const values = exportWebProfile().values;
    expect(values.crossfade_seconds).toBe(6);
    expect(values.theme_mode).toBe('DARK');
    expect(values.repeat_mode).toBe(0);
  });

  it('clamps, and reports what this device has no setting for', () => {
    const preview = previewWebProfile({ version: CUSTOMIZATION_VERSION, values: { crossfade_seconds: 99, glass_blur_dp: 20 } });
    expect(preview.profile.values.crossfade_seconds).toBe(12);
    expect(preview.issues).toContainEqual({ key: 'crossfade_seconds', reason: 'clamped' });
    expect(preview.issues).toContainEqual({ key: 'glass_blur_dp', reason: 'not on this device' });
    expect(preview.applies).toBe(1);
  });

  it('applies to the live stores, mapping repeat and lyric sources', () => {
    applyWebProfile({ version: 1, values: { repeat_mode: 1, lyrics_source_order: ['LRCLIB', 'NETEASE', 'KUGOU'], lyrics_sources: ['LRCLIB'] } });
    expect(usePlayer.getState().repeat).toBe('one');
    const order = useLyricsSettings.getState().order;
    expect(order.indexOf('lrclib')).toBeLessThan(order.indexOf('kugou'));
    expect(exportWebProfile().values.lyrics_sources).toEqual(['LRCLIB']);
  });

  it('leaves an unchanged setting alone, so Automix survives a pull', () => {
    usePlayer.getState().setAutomix(true);
    expect(previewWebProfile({ version: 1, values: { crossfade_seconds: 0 } }).applies).toBe(0);
    expect(applyWebProfile({ version: 1, values: { crossfade_seconds: 0 } })).toBe(0);
    expect(usePlayer.getState().automix).toBe(true);
    usePlayer.getState().setAutomix(false);
  });

  it('resets one section without touching another', () => {
    applyWebProfile({ version: 1, values: { crossfade_seconds: 5, theme_mode: 'LIGHT' } });
    resetWebSection('Audio');
    expect(exportWebProfile().values.crossfade_seconds).toBe(0);
    expect(exportWebProfile().values.theme_mode).toBe('LIGHT');
  });
});

describe('account sync', () => {
  beforeEach(() => {
    resetWebSection(null);
    localStorage.removeItem('ciel:profile-sync');
  });

  const stored = (values: object, at: number) =>
    new Response(JSON.stringify({ version: 1, values }), { status: 200, headers: { 'X-Ciel-Updated-At': String(at) } });

  it("takes the account's copy on the first sync", async () => {
    const request = vi.fn(async () => stored({ crossfade_seconds: 4 }, 100));
    expect(await syncWebProfile('u1', request)).toBe('pulled');
    expect(usePlayer.getState().crossfadeSec).toBe(4);
    expect(request).toHaveBeenCalledTimes(1);
  });

  it("pushes a local edit, keeping the other devices' keys", async () => {
    let body = '';
    const request = vi.fn(async (_path: string, init?: RequestInit) => {
      if (init?.method === 'PUT') {
        body = init.body as string;
        return new Response(JSON.stringify({ updated_at: 200 }), { status: 200 });
      }
      return stored({ tv_ui_scale: 1.2 }, 100);
    });
    await syncWebProfile('u1', request);
    usePlayer.getState().setCrossfade(7);
    expect(await syncWebProfile('u1', request)).toBe('pushed');
    const pushed = JSON.parse(body) as { values: Record<string, unknown> };
    expect(pushed.values.crossfade_seconds).toBe(7);
    expect(pushed.values.tv_ui_scale).toBe(1.2);
    expect(await syncWebProfile('u1', request)).toBe('nothing');
  });

  it('keeps lyric sources the web has no provider for', async () => {
    let body = '';
    const request = vi.fn(async (_path: string, init?: RequestInit) => {
      if (init?.method === 'PUT') {
        body = init.body as string;
        return new Response(JSON.stringify({ updated_at: 200 }), { status: 200 });
      }
      return stored({ lyrics_sources: ['KUGOU', 'NETEASE'], lyrics_source_order: ['KUGOU', 'NETEASE', 'LRCLIB'] }, 100);
    });
    await syncWebProfile('u1', request);
    usePlayer.getState().setCrossfade(3);
    await syncWebProfile('u1', request);
    const pushed = JSON.parse(body) as { values: Record<string, string[]> };
    expect(pushed.values.lyrics_sources).toContain('NETEASE');
    const order = pushed.values.lyrics_source_order!;
    expect(order.indexOf('NETEASE')).toBe(order.indexOf('KUGOU') + 1);
  });
});

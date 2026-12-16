import { describe, expect, it } from 'vitest';
import { mergeBuckets, normalizeStoredBuckets, parseCielBackup } from './replay';

describe('shared Ciel replay backups', () => {
  it('reads the current Android format and the older compatible desktop tag', () => {
    const bucket = { month: '2025-01', tracks: [{ id: 'abc', ms: 6000, plays: 1 }] };
    expect(parseCielBackup({ app: 'ciel', version: 1, listening: [bucket] }).buckets[0]?.tracks[0]?.id).toBe('abc');
    expect(parseCielBackup({ app: 'daze', version: 1, listening: [bucket] }).buckets[0]?.month).toBe('2025-01');
    expect(parseCielBackup(bucket).buckets[0]?.tracks[0]?.id).toBe('abc');
  });

  it('fills omitted fields from older bucket generators and skips undated legacy buckets', () => {
    const [bucket] = normalizeStoredBuckets([
      { month: '2024-02', tracks: [{ id: 'v', ms: 50, plays: 0 }] },
      { month: '__legacy__', tracks: [{ id: 'old', ms: 1000 }] },
    ]);
    expect(bucket?.hours).toHaveLength(24);
    expect(bucket?.tracks[0]?.days).toEqual({});
    expect(normalizeStoredBuckets([{ month: '__legacy__' }])).toEqual([]);
  });

  it('merges device history while preserving daily track detail', () => {
    const left = normalizeStoredBuckets([{ month: '2025-01', tracks: [{ id: 'x', ms: 100, plays: 1, days: { '2025-01-01': { ms: 100, plays: 1 } } }] }])[0]!;
    const right = normalizeStoredBuckets([{ month: '2025-01', tracks: [{ id: 'x', ms: 300, plays: 2, days: { '2025-01-02': { ms: 300, plays: 2 } } }] }])[0]!;
    const merged = mergeBuckets([left, right])[0]!;
    expect(merged.tracks[0]?.ms).toBe(400);
    expect(merged.tracks[0]?.days['2025-01-02']?.plays).toBe(2);
  });

  it('keeps per-session history across compatible month files and deduplicates sync copies', () => {
    const history = {
      id: 'session-1', trackId: 'x', title: 'Track X', artist: 'Artist X', startedAt: 1_735_689_600_000,
      listenedMs: 60_000, countedAsPlay: true,
    };
    const first = normalizeStoredBuckets([{ month: '2025-01', history: [history] }])[0]!;
    const synced = normalizeStoredBuckets([{ month: '2025-01', history: [{ ...history, listenedMs: 75_000 }] }])[0]!;
    const merged = mergeBuckets([first, synced])[0]!;
    expect(merged.history).toHaveLength(1);
    expect(merged.history[0]).toMatchObject({ title: 'Track X', listenedMs: 75_000 });
    expect(normalizeStoredBuckets([{ month: '2024-02', tracks: [] }])[0]?.history).toEqual([]);
  });

  it('rejects backup files from unrelated apps', () => {
    expect(() => parseCielBackup({ app: 'unrelated', version: 1, listening: [] })).toThrow('unsupported app');
  });
});

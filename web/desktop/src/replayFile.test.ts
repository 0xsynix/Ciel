import { gzipSync } from 'node:zlib';
import { describe, expect, it } from 'vitest';
import { parseReplayJsonBackup } from './replayFile';

describe('replay JSON imports', () => {
  it('reads an Android gzip month file', () => {
    const month = {
      version: 1,
      month: '2025-04',
      tracks: [{ id: 'track-a', title: 'Track A', artist: 'Artist A', ms: 120000, plays: 2, days: {} }],
      hours: Array.from({ length: 24 }, () => 0),
      days: { 3: 120000 },
    };
    const result = parseReplayJsonBackup(gzipSync(Buffer.from(JSON.stringify(month))), true);
    expect(result.file.app).toBe('ciel');
    expect(result.buckets[0]).toMatchObject({ month: '2025-04', tracks: [{ id: 'track-a', ms: 120000, plays: 2 }] });
  });

  it('reads a desktop Daze backup and rejects non backup JSON', () => {
    const daze = { app: 'daze', version: 1, listening: [{ month: '2025-05', tracks: [{ id: 'track-b' }] }] };
    expect(parseReplayJsonBackup(Buffer.from(JSON.stringify(daze))).file.app).toBe('daze');
    expect(() => parseReplayJsonBackup(Buffer.from('{"app":"unrelated"}'))).toThrow('unsupported app');
  });

  it('imports per-play profile JSON with measured time and private fields omitted', () => {
    const log = [{
      id: 'event-1', songKey: 'yt:track-c', songId: 123, title: 'Track C', artist: 'Artist C',
      album: 'Album C', artwork: 'https://example.test/art', durationSec: 240, playedSec: 87.5,
      timestampMs: Date.UTC(2024, 6, 12, 9), userId: 'private-user', uri: 'private-uri',
    }];
    const parsed = parseReplayJsonBackup(Buffer.from(JSON.stringify(log)));
    expect(parsed.buckets[0]?.tracks[0]).toMatchObject({ id: 'yt:track-c', title: 'Track C', ms: 87_500, plays: 1 });
    expect(parsed.buckets[0]?.history).toEqual([expect.objectContaining({
      trackId: 'yt:track-c', title: 'Track C', startedAt: Date.UTC(2024, 6, 12, 9), listenedMs: 87_500,
    })]);
    expect(parsed.unknownDurationPlays).toBe(0);
    expect(JSON.stringify(parsed.file)).not.toContain('private-user');
    expect(JSON.stringify(parsed.file)).not.toContain('private-uri');
  });

  it('imports service-history plays without treating track duration as listened time', () => {
    const archive = { entries: [{
      key: 'service-track@28928640', playedAtMs: Date.UTC(2024, 9, 3, 12),
      track: { id: 'service-track', title: 'Remote Track', artist: 'Remote Artist', durationMs: 240_000 },
      mirroredToRoom: false,
    }] };
    const parsed = parseReplayJsonBackup(Buffer.from(JSON.stringify(archive)));
    expect(parsed.buckets[0]?.tracks[0]).toMatchObject({ id: 'service-track', ms: 0, plays: 1, last: Date.UTC(2024, 9, 3, 12) });
    expect(parsed.buckets[0]?.history).toEqual([expect.objectContaining({
      trackId: 'service-track', title: 'Remote Track', startedAt: Date.UTC(2024, 9, 3, 12), listenedMs: 0,
    })]);
    expect(parsed.unknownDurationPlays).toBe(1);
  });

  it('preserves aggregate-only library counts as undated data', () => {
    const cache = { version: 1, playCounts: { track1: 11 }, recentlyPlayed: [{ id: 'track1', title: 'Cached Track', artist: 'Cached Artist' }] };
    const parsed = parseReplayJsonBackup(Buffer.from(JSON.stringify(cache)));
    expect(parsed.buckets).toEqual([]);
    expect(parsed.file.undated?.[0]?.tracks[0]).toMatchObject({ id: 'track1', title: 'Cached Track', plays: 11 });
  });

  it('uses saved library metadata to label older lifetime play counts', () => {
    const cache = {
      version: 1,
      playCounts: { oldLiked: 6, oldAlbum: 4, oldPlaylist: 2 },
      likedTracks: [{ id: 'oldLiked', title: 'Liked Song', artists: [{ name: 'Liked Artist' }], artworkUrl: 'https://example.test/liked.jpg' }],
      savedAlbums: [{ id: 'album', tracks: [{ id: 'oldAlbum', title: 'Album Song', artist: 'Album Artist', cover: 'https://example.test/album.jpg' }] }],
      savedPlaylists: [{ id: 'playlist', tracks: [{ id: 'oldPlaylist', title: 'Playlist Song', artist: 'Playlist Artist' }] }],
      recentlyPlayed: [],
    };
    const parsed = parseReplayJsonBackup(Buffer.from(JSON.stringify(cache)));
    expect(parsed.file.undated?.[0]?.tracks).toEqual(expect.arrayContaining([
      expect.objectContaining({ id: 'oldLiked', title: 'Liked Song', artist: 'Liked Artist', art: 'https://example.test/liked.jpg', plays: 6 }),
      expect.objectContaining({ id: 'oldAlbum', title: 'Album Song', artist: 'Album Artist', art: 'https://example.test/album.jpg', plays: 4 }),
      expect.objectContaining({ id: 'oldPlaylist', title: 'Playlist Song', artist: 'Playlist Artist', plays: 2 }),
    ]));
  });

  it('keeps legacy Daze totals without assigning them a month', () => {
    const backup = {
      app: 'daze', version: 1,
      listening: [{ month: '__legacy__', tracks: [{ id: 'old-track', title: 'Old Track', artist: 'Old Artist', ms: 72_000, plays: 3 }] }],
    };
    const parsed = parseReplayJsonBackup(Buffer.from(JSON.stringify(backup)));
    expect(parsed.buckets).toEqual([]);
    expect(parsed.file.undated?.[0]?.tracks[0]).toMatchObject({ id: 'old-track', ms: 72_000, plays: 3 });
    expect(parsed.unknownDurationPlays).toBe(0);
  });

  it('imports legacy preference counters without exporting credential fields', () => {
    const backup = {
      app: 'ciel', version: 1, listening: [],
      settings: {
        'count.track-a': { type: 'int', value: '4' },
        'recent.track-a': { type: 'long', value: '1700000000000' },
        'accessToken': { type: 'string', value: 'must-not-be-copied' },
      },
    };
    const parsed = parseReplayJsonBackup(Buffer.from(JSON.stringify(backup)));
    expect(parsed.file.undated?.[0]?.tracks).toEqual([
      { id: 'track-a', title: 'track-a', artist: '', album: null, art: null, ms: null, last: 1_700_000_000_000, plays: 4 },
    ]);
    expect(JSON.stringify(parsed.file.undated)).not.toContain('must-not-be-copied');
  });
});

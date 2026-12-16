import { useCallback, useEffect, useMemo, useState } from 'react';
import { Cloud, Download, History, Monitor, RotateCw, Upload } from 'lucide-react';
import { PageHeader } from '@/components/PageHeader';
import { desktop, useDesktopSettings, useSetDesktopSettings } from '@/desktop';
import type { ReplaySnapshot, StoredBucket } from '@ciel/shared/replay';
import { mergeBuckets } from '@ciel/shared/replay';
import { Toggle } from './IntegrationSettings';
import { settingsUi } from './settingsStyles';

function displayTime(ms: number): string {
  const minutes = Math.floor(ms / 60_000);
  const hours = Math.floor(minutes / 60);
  const remain = minutes % 60;
  return hours > 0 ? `${hours} hr ${remain} min` : `${minutes} min`;
}

function aggregate(snapshot: ReplaySnapshot | null): StoredBucket[] {
  if (!snapshot) return [];
  return mergeBuckets([...snapshot.local, ...snapshot.peers.flatMap((peer) => peer.months)]);
}

/** Desktop window, listening history, portable backup and Google Drive sync. */
export default function DesktopSettingsPage() {
  const settings = useDesktopSettings();
  const set = useSetDesktopSettings();
  const mac = desktop?.platform === 'darwin';
  const [snapshot, setSnapshot] = useState<ReplaySnapshot | null>(null);
  const [driveConnected, setDriveConnected] = useState(false);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const allBuckets = useMemo(() => aggregate(snapshot), [snapshot]);
  const listeningHistory = useMemo(() => {
    const entries = new Map<string, StoredBucket['history'][number]>();
    for (const bucket of allBuckets) for (const entry of bucket.history) {
      const previous = entries.get(entry.id);
      if (!previous || entry.listenedMs > previous.listenedMs) entries.set(entry.id, entry);
    }
    const all = [...entries.values()].sort((a, b) => b.startedAt - a.startedAt);
    return { count: all.length, recent: all.slice(0, 12) };
  }, [allBuckets]);
  const recent = useMemo(() => {
    const tracks = new Map<string, { id: string; title: string; artist: string; last: number; ms: number; plays: number; art: string | null; undated?: boolean }>();
    for (const bucket of allBuckets) for (const track of bucket.tracks) {
      const existing = tracks.get(track.id);
      if (!existing) tracks.set(track.id, { id: track.id, title: track.title, artist: track.artist, last: track.last, ms: track.ms, plays: track.plays, art: track.art });
      else {
        existing.last = Math.max(existing.last, track.last);
        existing.ms += track.ms;
        existing.plays += track.plays;
        existing.title ||= track.title;
        existing.artist ||= track.artist;
        existing.art ??= track.art;
      }
    }
    for (const archive of snapshot?.undated ?? []) for (const track of archive.tracks) {
      const id = `undated:${archive.source}:${track.id}`;
      tracks.set(id, { id, title: track.title, artist: track.artist, last: track.last ?? 0, ms: track.ms ?? 0, plays: track.plays, art: track.art, undated: true });
    }
    return [...tracks.values()].sort((a, b) => b.last - a.last).slice(0, 12);
  }, [allBuckets, snapshot]);
  const totalMs = allBuckets.reduce((sum, bucket) => sum + bucket.tracks.reduce((part, track) => part + track.ms, 0), 0)
    + (snapshot?.undated ?? []).reduce((sum, archive) => sum + archive.tracks.reduce((part, track) => part + (track.ms ?? 0), 0), 0);
  const undatedTracks = snapshot?.undated.reduce((sum, archive) => sum + archive.tracks.length, 0) ?? 0;
  const trackCount = allBuckets.reduce((sum, bucket) => sum + bucket.tracks.length, 0) + undatedTracks;
  const unknownDurationPlays = allBuckets.reduce((sum, bucket) => sum + bucket.tracks.reduce((count, track) => count + (track.ms === 0 ? track.plays : 0), 0), 0)
    + (snapshot?.undated ?? []).reduce((sum, archive) => sum + archive.tracks.reduce((count, track) => count + (track.ms === null || track.ms === 0 ? track.plays : 0), 0), 0);

  const refresh = useCallback(async () => {
    if (!desktop?.replay) return;
    const state = await desktop.replay.get();
    setSnapshot(state);
  }, []);

  useEffect(() => {
    void refresh().catch(() => undefined);
    void desktop?.drive?.status().then((status) => setDriveConnected(status.connected)).catch(() => undefined);
    const timer = window.setInterval(() => void refresh().catch(() => undefined), 15_000);
    return () => window.clearInterval(timer);
  }, [refresh]);

  const exportBackup = async () => {
    if (!desktop?.replay) return;
    setBusy(true);
    setMessage('');
    try {
      const result = await desktop.replay.exportBackup();
      if (!result.canceled) setMessage(`Backup saved to ${result.path}`);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Could not export the backup');
    } finally {
      setBusy(false);
    }
  };

  const importBackup = async () => {
    if (!desktop?.replay) return;
    setBusy(true);
    setMessage('');
    try {
      const result = await desktop.replay.importBackup();
      if (result.error) setMessage(result.error);
      else if (result.imported) {
        const undated = result.undatedTracks ? ` ${result.undatedTracks} tracks were undated.` : '';
        const unknownTime = result.unknownDurationPlays ? ` Listening time was unavailable for ${result.unknownDurationPlays} plays.` : '';
        const listens = result.historyEntries ? ` Restored ${result.historyEntries} individual listens.` : '';
        setMessage(`Imported ${result.tracks} dated tracks across ${result.months} months.${listens}${undated}${unknownTime}`);
        await refresh();
      }
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Could not import that backup');
    } finally {
      setBusy(false);
    }
  };

  const connectDrive = async () => {
    if (!desktop?.drive) return;
    setBusy(true);
    setMessage('');
    try {
      const result = await desktop.drive.signIn();
      setDriveConnected(result.connected);
      setMessage('Google Drive is connected.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Could not connect Google Drive');
    } finally {
      setBusy(false);
    }
  };

  const syncDrive = async () => {
    if (!desktop?.drive) return;
    setBusy(true);
    setMessage('');
    try {
      const result = await desktop.drive.sync();
      setMessage(`Synced ${result.months} months from this computer; ${result.downloaded} months received from ${Math.max(0, result.devices - 1)} other devices.`);
      await refresh();
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Google Drive sync failed');
    } finally {
      setBusy(false);
    }
  };

  const disconnectDrive = async () => {
    if (!desktop?.drive) return;
    setBusy(true);
    try {
      await desktop.drive.signOut();
      setDriveConnected(false);
      setMessage('Google Drive disconnected. The history saved on this computer remains available.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : 'Could not disconnect Google Drive');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className={settingsUi.centered}>
      <PageHeader title="Desktop" back fallback="/settings" />
      <div className={settingsUi.body}>
        <section className={settingsUi.group}>
          <Toggle
            label={mac ? 'Keep in Menu Bar When Closed' : 'Keep in System Tray When Closed'}
            detail={
              mac
                ? 'Closing the window keeps the music playing. Quit from the menu bar icon or with ⌘Q.'
                : 'Closing the window keeps the music playing. Quit from the tray icon.'
            }
            icon={<Monitor size={18} />}
            checked={settings.data?.closeToTray ?? true}
            onChange={(on) => set.mutate({ closeToTray: on })}
          />
        </section>

        <h2 className={settingsUi.sectionHeader}>Listening history</h2>
        <section className={settingsUi.group}>
          <div className="flex items-start gap-3 px-4 py-4">
            <History size={19} className="mt-0.5 shrink-0 text-secondary" />
            <div className="min-w-0">
              <div className="type-body font-medium text-primary">Replay from this computer</div>
              <div className="mt-1 type-caption text-secondary">
                {snapshot === null ? 'Loading listening history…' : `${trackCount} track entries · ${listeningHistory.count} individual listens · ${displayTime(totalMs)} measured listening · ${snapshot.peers.length} synced device${snapshot.peers.length === 1 ? '' : 's'}`}
              </div>
              {undatedTracks > 0 && <div className="mt-1 type-caption text-secondary">{undatedTracks} entries have no full date in their source backup. These totals stay in local and exported backups; monthly Drive sync uses dated Replay months.</div>}
              {unknownDurationPlays > 0 && <div className="mt-1 type-caption text-secondary">Listening time was not provided for {unknownDurationPlays} recorded plays.</div>}
            </div>
          </div>
          {listeningHistory.recent.length > 0 ? (
            <div className="border-t border-white/10 px-4 py-2">
              {listeningHistory.recent.map((listen) => (
                <div key={listen.id} className="flex items-center justify-between gap-3 py-2">
                  <div className="min-w-0">
                    <div className="truncate type-caption font-medium text-primary">{listen.title || listen.trackId}</div>
                    <div className="truncate type-caption text-secondary">{listen.artist || 'Unknown artist'}</div>
                  </div>
                  <div className="shrink-0 text-right type-caption text-secondary">
                    <div>{new Date(listen.startedAt).toLocaleString()}</div>
                    <div>{listen.listenedMs > 0 ? displayTime(listen.listenedMs) : 'Listening time unavailable'}</div>
                  </div>
                </div>
              ))}
            </div>
          ) : recent.length > 0 && (
            <div className="border-t border-white/10 px-4 py-2">
              {recent.map((track) => (
                <div key={track.id} className="flex items-center justify-between gap-3 py-2">
                  <div className="min-w-0">
                    <div className="truncate type-caption font-medium text-primary">{track.title || track.id}</div>
                    <div className="truncate type-caption text-secondary">{track.artist || 'Unknown artist'}</div>
                  </div>
                  <div className="shrink-0 text-right type-caption text-secondary">
                    <div>{track.undated ? (track.last ? `Last played ${new Date(track.last).toLocaleDateString()}` : 'Undated') : !track.last ? 'Undated' : new Date(track.last).toLocaleDateString()}</div>
                    <div>{track.ms > 0 ? displayTime(track.ms) : `${track.plays} plays · time unavailable`}</div>
                  </div>
                </div>
              ))}
            </div>
          )}
          <div className="flex flex-wrap gap-2 border-t border-white/10 px-4 py-3">
            <button type="button" disabled={busy} onClick={() => void exportBackup()} className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-2 type-caption text-primary disabled:opacity-50">
              <Download size={15} /> Save as JSON
            </button>
            <button type="button" disabled={busy} onClick={() => void importBackup()} className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-2 type-caption text-primary disabled:opacity-50">
              <Upload size={15} /> Restore a backup
            </button>
          </div>
        </section>

        <h2 className={settingsUi.sectionHeader}>Google Drive</h2>
        <section className={settingsUi.group}>
          <div className="flex items-start gap-3 px-4 py-4">
            <Cloud size={19} className="mt-0.5 shrink-0 text-secondary" />
            <div className="min-w-0 flex-1">
              <div className="type-body font-medium text-primary">Back up and sync Replay</div>
              <div className="mt-1 type-caption text-secondary">
                {driveConnected
                  ? 'Connected. Your desktop history uses its own device partition and can sync with Ciel Android.'
                  : 'Connect Google Drive to back up this computer and receive Replay history from your other Ciel devices.'}
              </div>
            </div>
          </div>
          <div className="flex flex-wrap gap-2 border-t border-white/10 px-4 py-3">
            {driveConnected ? (
              <>
                <button type="button" disabled={busy} onClick={() => void syncDrive()} className="inline-flex items-center gap-2 rounded-full bg-white/10 px-3 py-2 type-caption text-primary disabled:opacity-50">
                  <RotateCw size={15} /> Sync now
                </button>
                <button type="button" disabled={busy} onClick={() => void disconnectDrive()} className="rounded-full bg-white/10 px-3 py-2 type-caption text-primary disabled:opacity-50">
                  Disconnect
                </button>
              </>
            ) : (
              <button type="button" disabled={busy} onClick={() => void connectDrive()} className="rounded-full bg-white/10 px-3 py-2 type-caption text-primary disabled:opacity-50">
                Link Google Drive
              </button>
            )}
          </div>
        </section>
        {message && <p role="status" className="mt-3 break-words type-caption text-secondary">{message}</p>}
      </div>
    </div>
  );
}

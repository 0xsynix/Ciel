import { useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { playTrack } from '@/components/music/play';
import { fetchTrackLinks } from '@/data/music/api';
import type { Track } from '@/data/music/types';

/**
 * `/watch?v=<id>`: the song a Discord "Listen on Ciel" button or a shared link
 * points at. Browsers only start audio after a click, so the page shows the
 * song with a Play button rather than playing on load.
 */
export default function WatchPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const videoId = params.get('v')?.trim() ?? '';
  const [track, setTrack] = useState<Track | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (!/^[\w-]{11}$/.test(videoId)) return setFailed(true);
    let live = true;
    fetchTrackLinks(videoId)
      .then((t) => live && (t ? setTrack(t) : setFailed(true)))
      .catch(() => live && setFailed(true));
    return () => {
      live = false;
    };
  }, [videoId]);

  if (failed) return <PageHeader title="This song couldn’t be found" />;
  if (!track) return <p className="p-8 type-body text-secondary">Finding the song…</p>;
  return (
    <div className="mx-(--body-gutter) my-6 flex flex-col items-start gap-4">
      {track.thumbnail && <img src={track.thumbnail} alt="" className="size-60 rounded-xl object-cover" />}
      <div>
        <p className="type-title-2">{track.title}</p>
        <p className="type-body text-secondary">{track.artists.map((a) => a.name).join(', ')}</p>
      </div>
      <button
        type="button"
        className="rounded-full bg-key px-6 py-2 type-headline text-white"
        onClick={() => {
          playTrack(track);
          navigate('/home', { replace: true });
        }}
      >
        Play
      </button>
    </div>
  );
}

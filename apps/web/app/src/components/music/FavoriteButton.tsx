import { useState } from 'react';
import { StarFilledIcon, StarIcon } from '@/components/icons/Transport';
import { useLikeStatus, useSetLiked, useSignedIn } from '@/data/music/queries';
import { gated } from '@/state/signInGate';

interface FavoriteButtonProps {
  videoId: string | null;
  className?: string;
  size?: number;
}

/**
 * Apple's Favorite star, backed by YouTube Music's like (a liked song joins
 * Liked Music). A guest sees it too: tapping opens the sign-in gate, which
 * favorites the song once they are signed in. The state is read from the
 * track's watch page, as YouTube's own player reads it. The star bounces once
 * when a favorite succeeds; the global reduced-motion rule stills it.
 */
export function FavoriteButton({ videoId, className, size = 18 }: FavoriteButtonProps) {
  const signedIn = useSignedIn();
  const status = useLikeStatus(videoId);
  const setLiked = useSetLiked();
  const [bounce, setBounce] = useState(0);
  if (!videoId) return null;
  const liked = signedIn && status.data === 'LIKE';
  return (
    <button
      className={className}
      aria-label={liked ? 'Unfavorite' : 'Favorite'}
      aria-pressed={liked}
      disabled={signedIn && status.isPending}
      onClick={(event) => {
        event.stopPropagation();
        gated(signedIn, {
          reason: 'save favorites',
          run: () => setLiked.mutate({ videoId, liked: !liked }, { onSuccess: () => !liked && setBounce((n) => n + 1) }),
        });
      }}
    >
      <span key={bounce} className={`inline-grid ${bounce ? 'animate-symbol-bounce' : ''}`}>
        {liked ? <StarFilledIcon size={size} /> : <StarIcon size={size} />}
      </span>
    </button>
  );
}

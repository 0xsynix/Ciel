import { useEffect } from 'react';
import { useNavigate } from 'react-router';
import { Dialog, DialogButton } from '@/components/Dialog';
import { useExtension } from '@/extension/useExtension';
import { useSignedIn } from '@/data/music/queries';
import { config } from '@/config';
import { useSignInGate } from '@/state/signInGate';

const SIGN_IN_URL = 'https://accounts.google.com/ServiceLogin?service=youtube&continue=https://music.youtube.com/';

/**
 * Asks a guest to sign in to YouTube Music before a music write (favorites,
 * library, follows), and finishes what they tapped once they have. YouTube
 * is the account these writes land in and it authorizes them; this only
 * spares a guest the silent failure.
 */
export function SignInGateDialog() {
  const pending = useSignInGate((s) => s.pending);
  const cancel = useSignInGate((s) => s.cancel);
  const resume = useSignInGate((s) => s.resume);
  const signedIn = useSignedIn();
  const extension = useExtension();
  const navigate = useNavigate();

  useEffect(() => {
    if (pending && signedIn) resume();
  }, [pending, signedIn, resume]);

  if (!pending) return null;
  const needsExtension = !config.desktop && extension.state !== 'present';
  return (
    <Dialog
      title="Sign in to continue"
      description={
        needsExtension
          ? `To ${pending.reason}, Ciel needs your YouTube Music account, which it reaches through the Ciel extension. Add the extension, then sign in.`
          : `To ${pending.reason}, sign in to your YouTube Music account. Ciel finishes what you tapped as soon as you're signed in.`
      }
      onClose={cancel}
      actions={
        <>
          <DialogButton onClick={cancel}>Not now</DialogButton>
          {needsExtension ? (
            <DialogButton
              tone="primary"
              autoFocus
              onClick={() => {
                cancel();
                navigate('/extension');
              }}
            >
              Get the extension
            </DialogButton>
          ) : (
            <DialogButton tone="primary" autoFocus onClick={() => window.open(SIGN_IN_URL, '_blank', 'noreferrer')}>
              Continue with Google
            </DialogButton>
          )}
        </>
      }
    />
  );
}

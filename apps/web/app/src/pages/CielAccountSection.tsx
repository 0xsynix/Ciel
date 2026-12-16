import { useEffect, useState } from 'react';
import { UserRound } from 'lucide-react';
import { ConfirmDialog } from '@/components/ConfirmDialog';
import { useCielAccount } from '@/account/cielAccount';
import { settingsUi } from './settingsStyles';

const label = { google: 'Google', discord: 'Discord' } as const;

/**
 * The Ciel account: syncs this device's customization with the others signed
 * in to it. Music writes stay with YouTube Music; this account never holds them.
 */
export function CielAccountSection() {
  const { providers, session, busy, error, load, signIn, signOut, deleteAccount } = useCielAccount();
  const [confirmDelete, setConfirmDelete] = useState(false);

  useEffect(() => {
    void load();
  }, [load]);

  if (providers === null) return null;
  return (
    <section className={`${settingsUi.group} mb-3`} aria-label="Ciel account">
      <div className={settingsUi.integration}>
        <span className={settingsUi.integrationIcon} style={{ backgroundColor: '#636366' }}>
          <UserRound size={15} />
        </span>
        <span className={settingsUi.integrationName}>Ciel account</span>
        <span className={settingsUi.value}>
          {session ? session.user.name : providers.length ? 'Not signed in' : 'Not available on this server'}
        </span>
      </div>
      {!session &&
        providers.map((provider) => (
          <button key={provider} className={settingsUi.integrationPlain} disabled={busy} onClick={() => void signIn(provider)}>
            Continue with {label[provider]}
          </button>
        ))}
      {session && (
        <>
          <button className={settingsUi.integrationPlain} onClick={() => void signOut()}>
            Sign out
          </button>
          <button className={settingsUi.integrationPlain} onClick={() => void signOut(true)}>
            Sign out everywhere
          </button>
          <button className={`${settingsUi.integrationPlain} text-red-500`} onClick={() => setConfirmDelete(true)}>
            Delete Ciel account
          </button>
        </>
      )}
      {error && <p className="px-4 pb-3 type-footnote text-red-500" role="alert">{error}</p>}
      {confirmDelete && (
        <ConfirmDialog
          title="Delete your Ciel account?"
          confirmLabel="Delete"
          onCancel={() => setConfirmDelete(false)}
          onConfirm={() => {
            setConfirmDelete(false);
            void deleteAccount().catch(() => undefined);
          }}
        >
          Your synced settings are deleted and every device is signed out. Your YouTube Music library is not affected. This
          can't be undone.
        </ConfirmDialog>
      )}
    </section>
  );
}

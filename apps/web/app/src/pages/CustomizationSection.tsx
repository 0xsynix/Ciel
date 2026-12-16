import { useRef, useState } from 'react';
import { encodeProfile, type Section } from '@ciel/shared/customization';
import { ConfirmDialog } from '@/components/ConfirmDialog';
import { useCielAccount } from '@/account/cielAccount';
import {
  applyWebProfile,
  exportWebProfile,
  previewWebProfile,
  resetWebSection,
  syncWebProfile,
  webSections,
  type WebImport,
} from '@/customization/profile';
import { settingsUi } from './settingsStyles';

const SECTION_NAMES: Record<Section, string> = {
  Appearance: 'Appearance',
  Layout: 'Layout',
  IconsMotion: 'Icons and motion',
  Audio: 'Audio and playback',
  Lyrics: 'Lyrics',
  Signatures: 'Signatures',
  Sources: 'Sources',
  Advanced: 'Advanced',
};

const REASONS: Record<string, string> = {
  clamped: 'adjusted to fit',
  'wrong type': 'wrong type',
  'unknown option': 'unknown option',
  'not customizable': 'not part of a profile',
  'not an https address': 'not an https address',
  'not a profile': "that isn't a Ciel profile",
  'not on this device': 'not on this device',
};

/** Profiles: a file to carry this app's look and sound to another device, and the account's copy. */
export function CustomizationSection() {
  const { session, request } = useCielAccount();
  const [status, setStatus] = useState<string | null>(null);
  const [pending, setPending] = useState<WebImport | null>(null);
  const [resetChoice, setResetChoice] = useState<Section | 'all'>('all');
  const [confirmReset, setConfirmReset] = useState(false);
  const fileInput = useRef<HTMLInputElement>(null);

  const sync = () => {
    if (!session) return;
    syncWebProfile(session.user.id, request).then(
      (result) => setStatus({ pulled: 'Got your profile from your Ciel account.', pushed: 'Saved your profile to your Ciel account.', nothing: 'In step with your Ciel account.' }[result]),
      (e: unknown) => setStatus(`Couldn't sync: ${e instanceof Error ? e.message : 'unknown error'}`),
    );
  };

  const exportFile = () => {
    const url = URL.createObjectURL(new Blob([encodeProfile(exportWebProfile())], { type: 'application/json' }));
    const link = Object.assign(document.createElement('a'), { href: url, download: 'ciel-profile.json' });
    link.click();
    URL.revokeObjectURL(url);
    setStatus('Profile exported.');
  };

  const importFile = async (file: File) => {
    // A profile is a few kilobytes; anything far bigger is not one.
    if (file.size > 1 << 20) return setStatus("That isn't a Ciel profile.");
    setPending(previewWebProfile(await file.text()));
  };

  const resetLabel = resetChoice === 'all' ? 'everything' : SECTION_NAMES[resetChoice];

  return (
    <>
      <h2 className={settingsUi.sectionHeader}>Customization</h2>
      <section className={settingsUi.group} aria-label="Customization">
        <button className={settingsUi.integrationPlain} onClick={exportFile}>
          Save profile
        </button>
        <button className={settingsUi.integrationPlain} onClick={() => fileInput.current?.click()}>
          Load profile
        </button>
        <input
          ref={fileInput}
          type="file"
          accept="application/json,.json"
          hidden
          onChange={(e) => {
            const file = e.target.files?.[0];
            e.target.value = '';
            if (file) void importFile(file);
          }}
        />
        <div className={settingsUi.controlRow}>
          <label className={settingsUi.rowLabel} htmlFor="customization-reset">
            Reset
          </label>
          <select
            id="customization-reset"
            className={settingsUi.input}
            value={resetChoice}
            onChange={(e) => setResetChoice(e.target.value as Section | 'all')}
          >
            {webSections().map((s) => (
              <option key={s} value={s}>
                {SECTION_NAMES[s]}
              </option>
            ))}
            <option value="all">Everything</option>
          </select>
          <button className="type-body text-key" onClick={() => setConfirmReset(true)}>
            Reset…
          </button>
        </div>
        {session && (
          <button className={settingsUi.integrationPlain} onClick={sync}>
            Sync with your Ciel account now
          </button>
        )}
      </section>
      <p className={`${settingsUi.footer} mb-6`} role="status">
        {status ?? 'Carry your look and sound to another device. Signed in, they sync through your Ciel account.'}
      </p>

      {confirmReset && (
        <ConfirmDialog
          title={`Reset ${resetLabel}?`}
          confirmLabel="Reset"
          onCancel={() => setConfirmReset(false)}
          onConfirm={() => {
            setConfirmReset(false);
            resetWebSection(resetChoice === 'all' ? null : resetChoice);
            setStatus(`Reset ${resetLabel} to the defaults.`);
          }}
        >
          These settings return to how Ciel starts out. There’s no undo.
        </ConfirmDialog>
      )}
      {pending && (
        <ConfirmDialog
          title="Load this profile?"
          confirmLabel="Apply"
          onCancel={() => setPending(null)}
          onConfirm={() => {
            const applied = applyWebProfile(pending.profile);
            setPending(null);
            setStatus(`Profile imported: ${applied} settings changed.`);
          }}
        >
          <p>Settings that will change: {pending.applies}</p>
          {pending.issues.length > 0 && (
            <ul className="mt-2 max-h-48 overflow-y-auto type-footnote text-secondary">
              {pending.issues.map((issue) => (
                <li key={issue.key || 'file'}>
                  {issue.key ? `${issue.key}: ` : ''}
                  {REASONS[issue.reason] ?? issue.reason}
                </li>
              ))}
            </ul>
          )}
        </ConfirmDialog>
      )}
    </>
  );
}

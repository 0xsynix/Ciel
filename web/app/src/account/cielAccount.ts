import { create } from 'zustand';
import {
  accountFetch,
  exchangeCode,
  fetchProviders,
  pkcePair,
  randomString,
  sessionLive,
  SignedOutError,
  startUrl,
  type CielProvider,
  type CielSession,
} from '@ciel/shared/account';
import { config } from '@/config';

/**
 * The Ciel account on the web and desktop (the extension serves this same
 * site, so it shares it). Sign-in is the server's browser flow with PKCE:
 * the desktop runs it from its main process and keeps the session in the OS
 * keychain; a browser redirects to /auth/callback.
 */
interface DesktopAccount {
  session(): Promise<CielSession | null>;
  signIn(server: string, provider: string): Promise<CielSession>;
  signOut(server: string, everywhere: boolean): Promise<void>;
  forget(): Promise<void>;
}

const desktopAccount = (): DesktopAccount | null =>
  (window as { cielDesktop?: { account?: DesktopAccount } }).cielDesktop?.account ?? null;

const STORAGE_KEY = 'ciel.account.session';
const PENDING_KEY = 'ciel.account.pending';

// shortcut: a browser keeps the session in localStorage, readable by script on
// this origin. Desktop uses the OS keychain; move the web to an HttpOnly cookie
// once the site and the server share a site (a cross-site cookie is blocked).
function readStored(): CielSession | null {
  try {
    const session = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? 'null') as CielSession | null;
    return sessionLive(session) ? session : null;
  } catch {
    return null;
  }
}

function store(session: CielSession | null): void {
  if (desktopAccount()) return; // the main process owns it
  if (session) localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
  else localStorage.removeItem(STORAGE_KEY);
}

export interface CielAccountState {
  server: string;
  providers: CielProvider[] | null;
  session: CielSession | null;
  busy: boolean;
  error: string | null;
  load: () => Promise<void>;
  signIn: (provider: CielProvider) => Promise<void>;
  /** Finishes a browser redirect; returns where to go next. */
  complete: (params: URLSearchParams) => Promise<string>;
  signOut: (everywhere?: boolean) => Promise<void>;
  deleteAccount: () => Promise<void>;
  /** An account request; a 401 signs this device out. */
  request: (path: string, init?: RequestInit) => Promise<Response>;
}

export const useCielAccount = create<CielAccountState>((set, get) => {
  const signedOut = () => {
    store(null);
    void desktopAccount()?.forget();
    set({ session: null });
  };
  return {
    server: config.partyServerUrl,
    providers: null,
    session: null,
    busy: false,
    error: null,

    load: async () => {
      const { server } = get();
      const session = desktopAccount() ? await desktopAccount()!.session() : readStored();
      set({ session });
      set({ providers: await fetchProviders(server).catch(() => []) });
      if (session) {
        // Catches a session revoked elsewhere ("sign out everywhere", account deleted).
        await get().request('/api/me').catch(() => undefined);
      }
    },

    signIn: async (provider) => {
      const { server } = get();
      set({ busy: true, error: null });
      try {
        const desktop = desktopAccount();
        if (desktop) {
          set({ session: await desktop.signIn(server, provider) });
          return;
        }
        const { verifier, challenge } = await pkcePair();
        const state = randomString(24);
        const returnTo = location.pathname + location.search;
        sessionStorage.setItem(PENDING_KEY, JSON.stringify({ state, verifier, returnTo }));
        location.assign(startUrl(server, provider, { redirectUri: `${location.origin}/auth/callback`, state, challenge }));
      } catch (e) {
        set({ error: e instanceof Error ? e.message : 'Sign-in did not finish' });
      } finally {
        set({ busy: false });
      }
    },

    complete: async (params) => {
      const pending = JSON.parse(sessionStorage.getItem(PENDING_KEY) ?? 'null') as
        | { state: string; verifier: string; returnTo: string }
        | null;
      sessionStorage.removeItem(PENDING_KEY);
      const returnTo = pending?.returnTo?.startsWith('/') ? pending.returnTo : '/settings/account';
      const code = params.get('code');
      if (!pending || params.get('state') !== pending.state || !code) {
        set({ error: params.get('error') === 'access_denied' ? 'Sign-in was cancelled.' : 'Sign-in did not finish. Try again.' });
        return returnTo;
      }
      try {
        const session = await exchangeCode(get().server, code, pending.verifier, 'Ciel on the web');
        store(session);
        set({ session, error: null });
      } catch (e) {
        set({ error: e instanceof Error ? e.message : 'Sign-in did not finish' });
      }
      return returnTo;
    },

    signOut: async (everywhere = false) => {
      const { server, session } = get();
      const desktop = desktopAccount();
      if (desktop) {
        await desktop.signOut(server, everywhere);
        set({ session: null });
        return;
      }
      if (session) {
        await get().request(everywhere ? '/api/auth/logout-all' : '/api/auth/logout', { method: 'POST' }).catch(() => undefined);
      }
      signedOut();
    },

    deleteAccount: async () => {
      const response = await get().request('/api/me', { method: 'DELETE' });
      if (!response.ok) throw new Error('The account could not be deleted. Try again.');
      signedOut();
    },

    request: async (path, init) => {
      const { server, session } = get();
      if (!sessionLive(session)) {
        signedOut();
        throw new SignedOutError();
      }
      try {
        return await accountFetch(server, session, path, init);
      } catch (e) {
        if (e instanceof SignedOutError) signedOut();
        throw e;
      }
    },
  };
});

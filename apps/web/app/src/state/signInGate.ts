import { create } from 'zustand';

/**
 * The sign-in gate (spec §7): an account-only action a guest attempts is held
 * here, the gate dialog asks them to sign in, and the action runs once they
 * have. Hiding the control instead would leave guests unable to find it, and
 * the server (YouTube for music writes, the Ciel server for account routes)
 * refuses it either way.
 */
export interface GatedAction {
  /** What the gate says the action is for, e.g. "save favorites". */
  reason: string;
  run: () => void;
}

interface SignInGateState {
  pending: GatedAction | null;
  open: (action: GatedAction) => void;
  cancel: () => void;
  /** Called when sign-in lands: runs the held action once. */
  resume: () => void;
}

export const useSignInGate = create<SignInGateState>((set, get) => ({
  pending: null,
  open: (action) => set({ pending: action }),
  cancel: () => set({ pending: null }),
  resume: () => {
    const action = get().pending;
    set({ pending: null });
    action?.run();
  },
}));

/** Runs [action] now when signed in, otherwise opens the gate holding it. */
export function gated(signedIn: boolean, action: GatedAction): void {
  if (signedIn) action.run();
  else useSignInGate.getState().open(action);
}

import { beforeEach, describe, expect, it, vi } from 'vitest';
import { gated, useSignInGate } from './signInGate';

describe('sign-in gate', () => {
  beforeEach(() => useSignInGate.setState({ pending: null }));

  it('runs at once for a signed-in user', () => {
    const run = vi.fn();
    gated(true, { reason: 'save favorites', run });
    expect(run).toHaveBeenCalledOnce();
    expect(useSignInGate.getState().pending).toBeNull();
  });

  it('holds a guest action and runs it once after sign-in', () => {
    const run = vi.fn();
    gated(false, { reason: 'save favorites', run });
    expect(run).not.toHaveBeenCalled();
    useSignInGate.getState().resume();
    useSignInGate.getState().resume();
    expect(run).toHaveBeenCalledOnce();
  });

  it('drops the action when the guest declines', () => {
    const run = vi.fn();
    gated(false, { reason: 'save favorites', run });
    useSignInGate.getState().cancel();
    useSignInGate.getState().resume();
    expect(run).not.toHaveBeenCalled();
  });
});

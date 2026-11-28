import { useEffect } from 'react';
import { create } from 'zustand';

import { stubSessionSource, type SessionSource } from './session-source';

/** `loading` until the session source answered; the auth gate keeps the splash up meanwhile. */
export type SessionStatus = 'loading' | 'signedOut' | 'signedIn';

export type SessionState = {
  status: SessionStatus;
  /** Id of the signed-in user, `null` unless `status` is `signedIn`. */
  userId: string | null;
  /** Marks the user as signed in. P2-03 calls this after a successful login or restore. */
  signIn: (userId: string) => void;
  /** Clears the session. P1-04 calls this when a token refresh fails. */
  signOut: () => void;
};

export const useSessionStore = create<SessionState>()((set) => ({
  status: 'loading',
  userId: null,
  signIn: (userId) => set({ status: 'signedIn', userId }),
  signOut: () => set({ status: 'signedOut', userId: null }),
}));

/** The session as screens consume it: `const { status, userId, signIn, signOut } = useSession()`. */
export function useSession(): SessionState {
  return useSessionStore();
}

/**
 * Asks the source for the stored session and moves the store out of `loading`. An answer that
 * arrives after the session was already decided (for example a sign-in) is ignored.
 */
export async function restoreSession(source: SessionSource = stubSessionSource): Promise<void> {
  const { signIn, signOut } = useSessionStore.getState();
  try {
    const restored = await source.restore();
    if (useSessionStore.getState().status !== 'loading') return;
    if (restored.status === 'signedIn') signIn(restored.userId);
    else signOut();
  } catch {
    // An unreadable session is the same as no session: the user signs in again.
    if (useSessionStore.getState().status === 'loading') signOut();
  }
}

/** Runs `restoreSession` when the app mounts. Used once, by the root layout. */
export function useRestoreSession(source: SessionSource = stubSessionSource): void {
  useEffect(() => {
    void restoreSession(source);
  }, [source]);
}

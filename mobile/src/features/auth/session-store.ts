import { useEffect } from 'react';
import { create } from 'zustand';

import type { SessionSource } from './session-source';

/**
 * `loading` until the session source answered; the auth gate keeps the splash up meanwhile.
 * `unreachable`: stored tokens exist but the server could not be reached at startup; the root
 * layout shows a retry screen and the gate guards both stay closed.
 */
export type SessionStatus = 'loading' | 'signedOut' | 'signedIn' | 'unreachable';

export type SessionState = {
  status: SessionStatus;
  /** Id of the signed-in user, `null` unless `status` is `signedIn`. */
  userId: string | null;
  /** Marks the user as signed in after a successful sign-in or restore. */
  signIn: (userId: string) => void;
  /** Clears the session state only; `useAuth().signOut()` also ends it on the server and clears tokens. */
  signOut: () => void;
  /** The stored session could not be verified because the server was unreachable. */
  markUnreachable: () => void;
};

export const useSessionStore = create<SessionState>()((set) => ({
  status: 'loading',
  userId: null,
  signIn: (userId) => set({ status: 'signedIn', userId }),
  signOut: () => set({ status: 'signedOut', userId: null }),
  markUnreachable: () => set({ status: 'unreachable', userId: null }),
}));

/** The session as screens consume it: `const { status, userId, signIn, signOut } = useSession()`. */
export function useSession(): SessionState {
  return useSessionStore();
}

/**
 * Asks the source for the stored session and moves the store out of `loading` (or out of
 * `unreachable` on a retry). An answer that arrives after the session was already decided (for
 * example a sign-in) is ignored.
 */
export async function restoreSession(source: SessionSource): Promise<void> {
  const undecided = () => {
    const { status } = useSessionStore.getState();
    return status === 'loading' || status === 'unreachable';
  };
  const { signIn, signOut, markUnreachable } = useSessionStore.getState();
  try {
    const restored = await source.restore();
    if (!undecided()) return;
    if (restored.status === 'signedIn') signIn(restored.userId);
    else if (restored.status === 'unreachable') markUnreachable();
    else signOut();
  } catch {
    // Unreadable storage is the same as no session: the user signs in again.
    if (undecided()) signOut();
  }
}

/** Runs `restoreSession` when the app mounts. Used once, by the root layout. */
export function useRestoreSession(source: SessionSource): void {
  useEffect(() => {
    void restoreSession(source);
  }, [source]);
}

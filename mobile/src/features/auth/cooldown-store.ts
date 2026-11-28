import { create } from 'zustand';

/** Which emailed code a cooldown belongs to. */
export type CodeKind = 'verify' | 'reset';

export type Cooldown = { startedAt: number; endsAt: number };

type CooldownState = {
  /** When a new code may be requested (epoch milliseconds) and when the wait began, keyed by `kind:email`. */
  deadlines: Record<string, Cooldown>;
  /** Starts a countdown of `seconds` taken from the server (`resendCooldownSeconds` or `retryAfterSeconds`). */
  start: (kind: CodeKind, email: string, seconds: number) => void;
  reset: () => void;
};

export function cooldownKey(kind: CodeKind, email: string): string {
  return `${kind}:${email.trim().toLowerCase()}`;
}

/** The resend countdowns survive navigating between the auth screens. */
export const useCooldownStore = create<CooldownState>()((set) => ({
  deadlines: {},
  start: (kind, email, seconds) =>
    set((state) => {
      const startedAt = Date.now();
      return {
        deadlines: {
          ...state.deadlines,
          [cooldownKey(kind, email)]: { startedAt, endsAt: startedAt + seconds * 1000 },
        },
      };
    }),
  reset: () => set({ deadlines: {} }),
}));

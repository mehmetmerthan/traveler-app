import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';

import type { AuthService } from './auth-service';
import { cooldownKey, useCooldownStore, type CodeKind } from './cooldown-store';

const AuthContext = createContext<AuthService | null>(null);

/** Gives the screens the identity operations. The root layout mounts it with the real runtime. */
export function AuthProvider({ service, children }: { service: AuthService; children: ReactNode }) {
  return <AuthContext value={service}>{children}</AuthContext>;
}

export function useAuth(): AuthService {
  const service = useContext(AuthContext);
  if (!service) throw new Error('useAuth must be used inside an AuthProvider');
  return service;
}

/**
 * Whole seconds left before a new code may be requested for `email`, from the server's value
 * (`resendCooldownSeconds` or `retryAfterSeconds`). 0 when nothing is pending. Ticks once a
 * second only while a countdown runs.
 */
export function useResendCountdown(kind: CodeKind, email: string): number {
  const cooldown = useCooldownStore((state) => state.deadlines[cooldownKey(kind, email)]);
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (!cooldown) return;
    const tick = () => setNow(Date.now());
    const first = setTimeout(tick, 0);
    const timer = setInterval(() => {
      tick();
      if (Date.now() >= cooldown.endsAt) clearInterval(timer);
    }, 1000);
    return () => {
      clearTimeout(first);
      clearInterval(timer);
    };
  }, [cooldown]);

  if (!cooldown) return 0;
  // `now` can predate a countdown that just started; never count from before its start.
  const reference = Math.max(now, cooldown.startedAt);
  return Math.max(0, Math.ceil((cooldown.endsAt - reference) / 1000));
}

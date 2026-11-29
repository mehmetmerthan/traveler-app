import { createContext, useContext, type ReactNode } from 'react';

import type { PermissionHelper } from '@/lib/permissions';
import type { PushService } from '@/lib/push';

import type { PushRegistration } from './push-registration';

/** What the screens and the bridge need of push: the service, the permission and the registration. */
export type PushRuntime = {
  push: PushService;
  permission: PermissionHelper;
  registration: PushRegistration;
};

const PushContext = createContext<PushRuntime | null>(null);

/** Mounted by the root layout with the real adapters; tests mount it with fakes. */
export function PushProvider({ value, children }: { value: PushRuntime; children: ReactNode }) {
  return <PushContext value={value}>{children}</PushContext>;
}

export function usePush(): PushRuntime {
  const runtime = useContext(PushContext);
  if (!runtime) throw new Error('usePush must be used inside a PushProvider');
  return runtime;
}

import { Redirect } from 'expo-router';

import { SystemStatusScreen } from '@/features/system/system-status-screen';

/**
 * Development-only server status screen (the `ping` sample). In production builds `__DEV__` is
 * false: the route redirects home and no production screen links to it.
 */
export default function StatusRoute() {
  if (!__DEV__) return <Redirect href="/" />;
  return <SystemStatusScreen />;
}

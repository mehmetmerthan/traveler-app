import { router } from 'expo-router';
import { useCallback } from 'react';

import { useSession } from '@/features/auth/session-store';
import { routes } from '@/lib/routes';

/**
 * Opens a person's profile: the viewer's own profile tab for themselves, `/user/[id]` for anyone
 * else. Whether the viewer may see the content is the profile's business (it asks the server).
 */
export function useOpenProfile() {
  const { userId } = useSession();
  return useCallback(
    (profileId: string) =>
      router.push(profileId === userId ? routes.profile : routes.user(profileId)),
    [userId],
  );
}

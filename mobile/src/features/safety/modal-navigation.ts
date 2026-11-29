import { router } from 'expo-router';

import { routes } from '@/lib/routes';

/** Closes a safety modal. Deep-linked with nothing behind it, it lands on Home instead. */
export function closeModal() {
  if (router.canGoBack()) router.back();
  else router.replace(routes.home);
}

/**
 * Leaves a profile that was just blocked: closes the Block modal, then the profile under it.
 * With nothing left behind, Home. (The profile would show "not available" anyway; this just
 * does not make the viewer look at it.)
 */
export function leaveBlockedProfile() {
  closeModal();
  if (router.canGoBack()) router.back();
  else router.replace(routes.home);
}

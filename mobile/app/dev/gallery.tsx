import { Redirect } from 'expo-router';

import { GalleryScreen } from '@/features/dev/gallery-screen';

/**
 * Development-only component gallery (DESIGN_SYSTEM section 10). In production builds
 * `__DEV__` is false: the route redirects home and no production screen links to it.
 */
export default function GalleryRoute() {
  if (!__DEV__) return <Redirect href="/" />;
  return <GalleryScreen />;
}

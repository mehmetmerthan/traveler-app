import { router, type Href } from 'expo-router';

import { Button } from '@/ui';

/** Development-only entry to the component gallery. Renders nothing in production builds. */
export function DevGalleryLink() {
  if (!__DEV__) return null;
  return (
    <Button
      label="Component gallery (dev)"
      variant="ghost"
      icon="palette-outline"
      onPress={() => router.push('/dev/gallery' as Href)}
    />
  );
}

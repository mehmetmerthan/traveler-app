import {
  BricolageGrotesque_600SemiBold,
  BricolageGrotesque_700Bold,
} from '@expo-google-fonts/bricolage-grotesque';
import {
  Figtree_400Regular,
  Figtree_500Medium,
  Figtree_600SemiBold,
  Figtree_700Bold,
} from '@expo-google-fonts/figtree';
import { useFonts } from 'expo-font';
import { useEffect, useState } from 'react';

import { fontFamilies, fontLoadTimeoutMs } from './typography';

/** Font files bundled with the app, keyed by the family names in `fontFamilies`. */
export const fontAssets = {
  [fontFamilies.displaySemiBold]: BricolageGrotesque_600SemiBold,
  [fontFamilies.displayBold]: BricolageGrotesque_700Bold,
  [fontFamilies.bodyRegular]: Figtree_400Regular,
  [fontFamilies.bodyMedium]: Figtree_500Medium,
  [fontFamilies.bodySemiBold]: Figtree_600SemiBold,
  [fontFamilies.bodyBold]: Figtree_700Bold,
};

/**
 * Loads the bundled fonts. `ready` is true once loading finished, failed, or took longer than
 * `fontLoadTimeoutMs`: in the last two cases the app opens with the system font, so the
 * splash screen can never hang.
 */
export function useAppFonts(): { ready: boolean; failed: boolean } {
  const [loaded, error] = useFonts(fontAssets);
  const [timedOut, setTimedOut] = useState(false);

  useEffect(() => {
    if (loaded || error) return;
    const timer = setTimeout(() => setTimedOut(true), fontLoadTimeoutMs);
    return () => clearTimeout(timer);
  }, [loaded, error]);

  return {
    ready: loaded || error !== null || timedOut,
    failed: !loaded && (error !== null || timedOut),
  };
}

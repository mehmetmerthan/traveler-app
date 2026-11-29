import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { IconButton, radii, useTheme } from '@/ui';

/**
 * Zoom in and out (MAP-5), besides pinch and double tap: two stacked 44 pt buttons on an opaque
 * `primarySoft` base with `mid` elevation so they read over any tiles. A button is disabled at
 * its limit instead of doing nothing.
 */
export function MapZoomControls({
  canZoomIn,
  canZoomOut,
  onZoomIn,
  onZoomOut,
}: {
  canZoomIn: boolean;
  canZoomOut: boolean;
  onZoomIn: () => void;
  onZoomOut: () => void;
}) {
  const { t } = useTranslation();
  const { spacing, elevation } = useTheme();
  return (
    <View
      style={{
        position: 'absolute',
        right: spacing.lg,
        bottom: spacing.lg,
        gap: spacing.sm,
      }}
    >
      <IconButton
        testID="map-zoom-in"
        icon="plus"
        label={t('map.zoomIn')}
        variant="tonal"
        disabled={!canZoomIn}
        onPress={onZoomIn}
        style={{ boxShadow: elevation.mid, borderRadius: radii.pill }}
      />
      <IconButton
        testID="map-zoom-out"
        icon="minus"
        label={t('map.zoomOut')}
        variant="tonal"
        disabled={!canZoomOut}
        onPress={onZoomOut}
        style={{ boxShadow: elevation.mid, borderRadius: radii.pill }}
      />
    </View>
  );
}

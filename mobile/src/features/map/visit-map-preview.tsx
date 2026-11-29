import { router } from 'expo-router';
import { useMemo, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View, useWindowDimensions } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Notice, Skeleton, Text, Touchable, aspectRatios, sizes, useTheme } from '@/ui';

import { fitRegion } from './geo';
import { MapSurface } from './map-surface';
import { useClusteredMarkers } from './use-clustered-markers';
import { useVisitMap } from './use-visit-map';

/** The counts line under a map: "12 places, 4 cities, 2 countries" in the current language. */
export function useVisitCounts(
  places: number,
  cities: number | undefined,
  countries: number | undefined,
) {
  const format = useFormat();
  const { t } = useTranslation();
  return {
    places: format.count('map.counts.places', places),
    cities: format.count('map.counts.cities', cities ?? 0),
    countries: format.count('map.counts.countries', countries ?? 0),
    line: t('map.counts.line', {
      places: format.count('map.counts.places', places),
      cities: format.count('map.counts.cities', cities ?? 0),
      countries: format.count('map.counts.countries', countries ?? 0),
    }),
  };
}

/**
 * The profile Overview's map (PRF-3): a static `MapSurface` fitted around every visited place,
 * with the counts of places, cities and countries, that opens the visit map. It shows its own
 * loading skeleton, a retry when the request fails, and the caller's `empty` node (the section's
 * designed empty state) while there are no visits.
 */
export function VisitMapPreview({ userId, empty }: { userId: string; empty: ReactNode }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const errorMessage = useErrorMessage();
  const map = useVisitMap(userId);
  const { refetch } = map;
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  const { width } = useWindowDimensions();
  const viewWidth = width - 2 * sizes.screenPadding - 2 * spacing.lg;

  const region = useMemo(() => fitRegion(map.places, aspectRatios.cover), [map.places]);
  const { markers } = useClusteredMarkers(map.places, region, viewWidth);
  const counts = useVisitCounts(
    map.places.length,
    map.regions?.cities.length,
    map.regions?.countries.length,
  );

  if (!map.loaded) {
    if (map.error) {
      return (
        <Notice
          testID="map-preview-error"
          tone="danger"
          title={t('map.preview.errorTitle')}
          body={errorMessage(map.error)}
          actions={[
            {
              label: t('ui.retry'),
              onPress: () => void refetch().catch(() => undefined),
              variant: 'primary',
              loading: map.loading,
            },
          ]}
        />
      );
    }
    return <Skeleton testID="map-preview-skeleton" shape="block" />;
  }

  if (map.hidden) {
    return (
      <Text testID="map-preview-hidden" variant="body" color="textSecondary">
        {t('map.hidden.body')}
      </Text>
    );
  }

  if (!region) return <>{empty}</>;

  return (
    <View testID="map-preview" style={{ gap: spacing.md }}>
      <Touchable
        accessibilityRole="button"
        accessibilityLabel={t('map.preview.open', { counts: counts.line })}
        onPress={() => router.push(routes.visitMap(userId))}
      >
        <MapSurface
          testID="map-preview-surface"
          latitude={region.latitude}
          longitude={region.longitude}
          initialRegion={region}
          markers={markers}
          accessibilityLabel={t('map.preview.label', { counts: counts.line })}
        />
      </Touchable>
      <Text testID="map-preview-counts" variant="caption" color="textSecondary">
        {counts.line}
      </Text>
    </View>
  );
}

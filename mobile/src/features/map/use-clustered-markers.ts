import { useMemo } from 'react';

import { createClusterIndex, type MarkerItem } from './clustering';
import { regionBounds, regionZoom, type Region } from './geo';
import type { MapMarkerSpec } from './map-surface';
import { viewportMargin } from './maps-settings';
import type { VisitedPlace } from './use-visit-map';

/**
 * The markers to draw for the visited places in a region: clusters computed on the device for the
 * region's zoom (MAP-6), limited to the places in view plus a margin so a few thousand places never
 * mean a few thousand native markers. The index is rebuilt only when the places change.
 */
export function useClusteredMarkers(
  places: readonly VisitedPlace[],
  region: Region | null,
  viewWidth: number,
  selectedPlaceId?: string | null,
): { items: MarkerItem[]; markers: MapMarkerSpec[] } {
  const index = useMemo(
    () =>
      createClusterIndex(
        places.map((place) => ({
          id: place.placeId,
          latitude: place.latitude,
          longitude: place.longitude,
        })),
      ),
    [places],
  );
  const categories = useMemo(
    () => new Map(places.map((place) => [place.placeId, place.category])),
    [places],
  );

  const items = useMemo(
    () =>
      region
        ? index.clusterAt(regionZoom(region, viewWidth), regionBounds(region, viewportMargin))
        : [],
    [index, region, viewWidth],
  );

  const markers = useMemo<MapMarkerSpec[]>(
    () =>
      items.map((item) =>
        item.kind === 'cluster'
          ? {
              kind: 'cluster',
              id: item.id,
              latitude: item.latitude,
              longitude: item.longitude,
              count: item.count,
            }
          : {
              kind: 'point',
              id: item.id,
              latitude: item.latitude,
              longitude: item.longitude,
              category: categories.get(item.id) ?? 'OTHER',
              selected: item.id === selectedPlaceId,
            },
      ),
    [items, categories, selectedPlaceId],
  );

  return { items, markers };
}

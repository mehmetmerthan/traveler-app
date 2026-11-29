import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useMemo, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View, useWindowDimensions } from 'react-native';

import { useSession } from '@/features/auth/session-store';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { DataState } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { routes } from '@/lib/routes';
import {
  Card,
  EmptyState,
  Icon,
  Screen,
  Skeleton,
  SkeletonGroup,
  Text,
  sizes,
  useReduceMotion,
  useTheme,
} from '@/ui';

import { canZoom, expandRegion, fitRegion, zoomRegion, type Region } from './geo';
import { MapSurface, type MapMarkerSpec, type MapSurfaceHandle } from './map-surface';
import { MapZoomControls } from './map-zoom-controls';
import { mapHeightShare, regionAnimationMs } from './maps-settings';
import { PlaceVisitsSheet } from './place-visits-sheet';
import { RegionsSheet, type RegionsTab } from './regions-sheet';
import { useClusteredMarkers } from './use-clustered-markers';
import { useVisitMap, type VisitMap } from './use-visit-map';
import { useVisitCounts } from './visit-map-preview';

function leaveScreen() {
  if (router.canGoBack()) router.back();
  else router.replace(routes.profile);
}

function MapSkeleton() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <SkeletonGroup
      testID="visit-map-skeleton"
      accessibilityLabel={t('map.loading')}
      style={{ flex: 1, gap: spacing.lg, paddingBottom: spacing.lg }}
    >
      <Skeleton shape="block" style={{ flex: 1 }} />
      <Skeleton
        shape="block"
        height={sizes.avatarXl}
        style={{ marginHorizontal: sizes.screenPadding }}
      />
    </SkeletonGroup>
  );
}

/** One of the three counts at the foot of the map. */
function Count({ value, label }: { value: number; label: string }) {
  const { spacing } = useTheme();
  return (
    <View style={{ flex: 1, gap: spacing.xxs }}>
      <Text variant="numeral">{String(value)}</Text>
      <Text variant="caption" color="textSecondary">
        {label}
      </Text>
    </View>
  );
}

/** The loaded map: the surface with its zoom controls, the counts card and the two sheets. */
function VisitMapContent({ userId, map }: { userId: string; map: VisitMap }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const reduceMotion = useReduceMotion();
  const { width, height } = useWindowDimensions();
  const mapRef = useRef<MapSurfaceHandle>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [regionsTab, setRegionsTab] = useState<RegionsTab | null>(null);
  const [lastTab, setLastTab] = useState<RegionsTab>('places');
  const [initial, setInitial] = useState<Region | null>(null);
  const [moved, setMoved] = useState<Region | null>(null);

  // The map opens on every marker once and then stays where the user put it, even when a
  // refetch brings new places: the markers grow, the view does not jump.
  const frameAspect = width / (height * mapHeightShare);
  const fit = useMemo(() => fitRegion(map.places, frameAspect), [map.places, frameAspect]);
  if (!initial && fit) setInitial(fit);
  const region = moved ?? initial;

  const { items, markers } = useClusteredMarkers(map.places, region, width, selectedId);
  const counts = useVisitCounts(
    map.places.length,
    map.regions?.cities.length,
    map.regions?.countries.length,
  );
  const selectedPlace = map.places.find((place) => place.placeId === selectedId) ?? null;

  const moveTo = useCallback(
    (next: Region) => {
      mapRef.current?.animateToRegion(next, reduceMotion ? 0 : regionAnimationMs);
      setMoved(next);
    },
    [reduceMotion],
  );

  const onMarkerPress = (marker: MapMarkerSpec) => {
    if (marker.kind === 'point') {
      setSelectedId(marker.id);
      return;
    }
    // A cluster opens to the region that holds its places, closer than the current view.
    const cluster = items.find((item) => item.id === marker.id);
    if (region && cluster?.kind === 'cluster') {
      moveTo(expandRegion(cluster.members, region, frameAspect));
    }
  };

  const openRegions = (tab: RegionsTab) => {
    setLastTab(tab);
    setRegionsTab(tab);
  };

  return (
    <View style={{ flex: 1 }}>
      <View style={{ flex: 1 }}>
        {initial ? (
          <MapSurface
            ref={mapRef}
            testID="visit-map"
            fill
            interactive
            latitude={initial.latitude}
            longitude={initial.longitude}
            initialRegion={initial}
            markers={markers}
            onRegionChange={setMoved}
            onMarkerPress={onMarkerPress}
            accessibilityLabel={t('map.label', { counts: counts.line })}
          />
        ) : null}
        {region ? (
          <MapZoomControls
            canZoomIn={canZoom(region, 'in')}
            canZoomOut={canZoom(region, 'out')}
            onZoomIn={() => moveTo(zoomRegion(region, 'in'))}
            onZoomOut={() => moveTo(zoomRegion(region, 'out'))}
          />
        ) : null}
      </View>

      <View style={{ padding: sizes.screenPadding }}>
        <Card
          testID="visit-map-summary"
          onPress={() => openRegions(lastTab)}
          accessibilityLabel={t('map.summary.label', { counts: counts.line })}
          accessibilityHint={t('map.summary.hint')}
          style={{ gap: spacing.md }}
        >
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
            <Count value={map.places.length} label={t('map.regions.places')} />
            <Count value={map.regions?.cities.length ?? 0} label={t('map.regions.cities')} />
            <Count value={map.regions?.countries.length ?? 0} label={t('map.regions.countries')} />
            <Icon name="chevron-up" color="textSecondary" />
          </View>
        </Card>
      </View>

      <PlaceVisitsSheet userId={userId} place={selectedPlace} onClose={() => setSelectedId(null)} />
      <RegionsSheet
        visible={regionsTab !== null}
        tab={regionsTab ?? lastTab}
        onTabChange={(tab) => {
          setLastTab(tab);
          setRegionsTab(tab);
        }}
        places={map.places}
        regions={map.regions}
        onClose={() => setRegionsTab(null)}
        onSelectCity={(cityKey) => {
          setRegionsTab(null);
          router.push(routes.city(cityKey));
        }}
        onSelectPlace={(place) => {
          setRegionsTab(null);
          setSelectedId(place.placeId);
          if (region) moveTo(expandRegion([place], region, frameAspect));
        }}
      />
    </View>
  );
}

/**
 * The personal visit map (PRD section 16, `/user/[userId]/map`): one marker per visited place,
 * grouped into clusters on the device, zoom controls, the counts of places, cities and countries
 * with their lists, and a sheet with the place and the user's visits there for a tapped marker.
 * The map holds only completed check-ins and never asks for the device location (MAP-8); it
 * grows by itself because the screen reloads whenever it is seen again (MAP-7).
 */
export function VisitMapScreen() {
  const { t } = useTranslation();
  const { userId } = useLocalSearchParams<{ userId?: string }>();
  const { userId: sessionUserId } = useSession();
  const id = userId ?? '';
  const map = useVisitMap(userId);
  const { refetch } = map;
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));

  const gone = !!map.error && !map.loaded && normalizeError(map.error).code === 'NOT_FOUND';
  const own = sessionUserId === id;

  return (
    <>
      <Stack.Screen options={{ title: t('map.title') }} />
      <Screen testID="screen-visitMap" scroll={false} padded={false} edges={['bottom']}>
        {gone ? (
          <View style={{ flex: 1, justifyContent: 'center' }}>
            <EmptyState
              testID="visit-map-gone"
              tone="neutral"
              icon="map-marker-off-outline"
              title={t('map.gone.title')}
              body={t('map.gone.body')}
              action={{ label: t('map.gone.action'), onPress: leaveScreen, variant: 'secondary' }}
            />
          </View>
        ) : (
          <DataState
            testID="visit-map-state"
            data={map.loaded ? map : undefined}
            loading={map.loading}
            error={map.error}
            onRetry={() => void refetch().catch(() => undefined)}
            skeleton={<MapSkeleton />}
          >
            {(data) =>
              data.hidden ? (
                <View style={{ flex: 1, justifyContent: 'center' }}>
                  <EmptyState
                    testID="visit-map-hidden"
                    tone="neutral"
                    icon="lock-outline"
                    title={t('map.hidden.title')}
                    body={t('map.hidden.body')}
                  />
                </View>
              ) : data.places.length === 0 ? (
                <View style={{ flex: 1, justifyContent: 'center' }}>
                  <EmptyState
                    testID="visit-map-empty"
                    icon="map-marker-plus-outline"
                    title={own ? t('map.empty.ownTitle') : t('map.empty.otherTitle')}
                    body={own ? t('map.empty.ownBody') : t('map.empty.otherBody')}
                    action={
                      own
                        ? {
                            label: t('map.empty.action'),
                            icon: 'map-marker-check',
                            onPress: () => router.push(routes.newCheckIn),
                          }
                        : undefined
                    }
                  />
                </View>
              ) : (
                <VisitMapContent userId={id} map={data} />
              )
            }
          </DataState>
        )}
      </Screen>
    </>
  );
}

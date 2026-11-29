import { useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useCallback, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { MapSurface } from '@/features/map';
import { DataState, useRefresh } from '@/features/system/data-state';
import { useErrorMessage } from '@/lib/api';
import { routes } from '@/lib/routes';
import {
  Button,
  EmptyState,
  Notice,
  Screen,
  Skeleton,
  SkeletonGroup,
  Text,
  ThemedRefreshControl,
  useTheme,
} from '@/ui';

import { PlaceBadges } from './place-badges';
import { PlaceCheckInItem, PlaceCheckInsSkeleton } from './place-check-in-item';
import { PlaceHero } from './place-hero';
import type { PlaceDetail } from './place-types';
import { PlaceVisitCard } from './place-visit-card';
import { PlaceCheckInsDocument, PlaceDetailDocument } from './places-operations';
import { useRefetchOnRefocus } from './use-refetch-on-refocus';

function PlaceSkeleton() {
  const { t } = useTranslation();
  const { spacing, sizes, aspectRatios } = useTheme();
  return (
    <SkeletonGroup
      testID="place-skeleton"
      accessibilityLabel={t('places.detail.loading')}
      style={{ gap: spacing.lg, paddingTop: spacing.lg }}
    >
      <Skeleton shape="block" height={sizes.avatarXl * aspectRatios.photo} />
      <Skeleton shape="line" width="70%" height={sizes.iconLg} />
      <Skeleton shape="line" width="35%" />
      <Skeleton shape="line" width="55%" />
      <Skeleton shape="block" height={sizes.buttonHeightLg} />
      <Skeleton shape="block" height={sizes.avatarXl} />
    </SkeletonGroup>
  );
}

/** Everything above the check-ins list; renders once the place is known. */
function PlaceContent({ place }: { place: PlaceDetail }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <View style={{ gap: spacing.xl, paddingTop: spacing.lg, paddingBottom: spacing.lg }}>
      <PlaceHero place={place} />
      <Button
        testID="place-check-in"
        label={t('places.detail.checkInHere')}
        icon="map-marker-check"
        size="lg"
        fullWidth
        onPress={() => router.push(routes.compose(place.id))}
      />
      <PlaceVisitCard place={place} />
      <MapSurface
        testID="place-map"
        latitude={place.latitude}
        longitude={place.longitude}
        points={[{ id: place.id, latitude: place.latitude, longitude: place.longitude }]}
        accessibilityLabel={t('places.detail.mapLabel', { name: place.name })}
      />
      <PlaceBadges place={place} />
      <Text variant="title3" accessibilityRole="header">
        {t('places.detail.checkIns.title')}
      </Text>
    </View>
  );
}

/**
 * Place detail (PLC-1, PLC-2): the place, the viewer's visits, a map preview, the badges a check-in
 * here can earn and the check-ins the viewer may see, newest first, a page at a time. Visibility
 * of check-ins is decided by the server; this screen only shows what `placeCheckIns` returns.
 */
export function PlaceScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const errorMessage = useErrorMessage();
  const { placeId } = useLocalSearchParams<{ placeId?: string }>();
  const id = placeId ?? '';

  const detail = useQuery(PlaceDetailDocument, {
    variables: { id },
    skip: !placeId,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const checkIns = useQuery(PlaceCheckInsDocument, {
    variables: { placeId: id },
    skip: !placeId,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const place = detail.data?.place;
  const connection = checkIns.data?.placeCheckIns;

  const { refetch: refetchDetail } = detail;
  const { refetch: refetchCheckIns } = checkIns;
  const refetchAll = useCallback(
    () => Promise.all([refetchDetail(), refetchCheckIns()]),
    [refetchDetail, refetchCheckIns],
  );
  const { refreshing, onRefresh } = useRefresh(refetchAll);
  useRefetchOnRefocus(() => void refetchAll().catch(() => undefined));

  const [loadingMore, setLoadingMore] = useState(false);
  const [moreError, setMoreError] = useState<unknown>(null);
  const inFlight = useRef(false);
  const endCursor = connection?.pageInfo.endCursor;
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const { fetchMore } = checkIns;
  const loadMore = useCallback(async () => {
    if (inFlight.current || !hasNextPage || !endCursor) return;
    inFlight.current = true;
    setLoadingMore(true);
    setMoreError(null);
    try {
      await fetchMore({ variables: { after: endCursor } });
    } catch (error) {
      setMoreError(error ?? new Error('fetchMore failed'));
    } finally {
      inFlight.current = false;
      setLoadingMore(false);
    }
  }, [fetchMore, hasNextPage, endCursor]);

  const listError = checkIns.error && !connection ? checkIns.error : null;
  const edges = place && connection ? connection.edges : [];

  return (
    <>
      <Stack.Screen options={{ title: place?.name ?? t('places.detail.title') }} />
      <Screen testID="screen-place" scroll={false} edges={['bottom']}>
        <FlatList
          testID="place-list"
          data={edges}
          keyExtractor={(edge) => edge.node.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void loadMore()}
          onEndReachedThreshold={0.5}
          contentContainerStyle={{ gap: spacing.md, paddingBottom: spacing.xl }}
          ListHeaderComponent={
            <DataState
              testID="place-state"
              data={place}
              loading={detail.loading}
              error={detail.error}
              onRetry={() => void detail.refetch().catch(() => undefined)}
              skeleton={<PlaceSkeleton />}
            >
              {(data) => <PlaceContent place={data} />}
            </DataState>
          }
          renderItem={({ item }) => <PlaceCheckInItem checkIn={item.node} />}
          ListEmptyComponent={
            !place ? undefined : listError ? (
              <Notice
                testID="place-check-ins-error"
                tone="danger"
                title={t('places.detail.checkIns.errorTitle')}
                body={errorMessage(listError)}
                actions={[
                  {
                    label: t('ui.retry'),
                    onPress: () => void checkIns.refetch().catch(() => undefined),
                    variant: 'primary',
                    loading: checkIns.loading,
                  },
                ]}
              />
            ) : !connection ? (
              <PlaceCheckInsSkeleton
                testID="place-check-ins-skeleton"
                label={t('places.detail.checkIns.loading')}
              />
            ) : (
              <EmptyState
                testID="place-check-ins-empty"
                tone="neutral"
                icon="account-group-outline"
                title={t('places.detail.checkIns.empty.title')}
                body={t('places.detail.checkIns.empty.body')}
              />
            )
          }
          ListFooterComponent={
            edges.length > 0 && hasNextPage ? (
              moreError ? (
                <Notice
                  testID="place-check-ins-more-error"
                  tone="danger"
                  title={t('places.detail.checkIns.moreErrorTitle')}
                  body={errorMessage(moreError)}
                  actions={[{ label: t('ui.retry'), onPress: () => void loadMore() }]}
                />
              ) : loadingMore ? (
                <PlaceCheckInsSkeleton
                  testID="place-check-ins-more-loading"
                  label={t('places.detail.checkIns.loading')}
                />
              ) : (
                <Button
                  testID="place-check-ins-more"
                  label={t('places.detail.checkIns.more')}
                  variant="secondary"
                  onPress={() => void loadMore()}
                />
              )
            ) : undefined
          }
        />
      </Screen>
    </>
  );
}

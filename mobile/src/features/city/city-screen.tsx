import { useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { PlaceRow, PlaceRowsSkeleton } from '@/features/places/place-row';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useLoadMore } from '@/features/system/use-load-more';
import type { CityPlaceGroup } from '@/graphql/graphql';
import { normalizeError } from '@/lib/api';
import { useOnReconnect } from '@/lib/connectivity';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Chip, EmptyState, Screen, ThemedRefreshControl, useTheme } from '@/ui';

import { CityPlacesDocument, CityDocument } from './city-operations';
import { CityBadgeArea, CityHero, CitySkeleton, type CityData } from './city-parts';

/** The first group that holds places, or the first group (the server sends them in a fixed order). */
function defaultGroup(city: CityData): CityPlaceGroup {
  const first = city.placeGroups.find((group) => group.placesCount > 0) ?? city.placeGroups[0];
  return first?.group ?? 'LANDMARKS';
}

/** The page of one city (EXP-6): name and country, the badge area, and its places by group. */
export function CityScreen() {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const { cityCode } = useLocalSearchParams<{ cityCode?: string }>();
  const code = typeof cityCode === 'string' ? cityCode : '';
  const [chosen, setChosen] = useState<CityPlaceGroup | null>(null);

  const cityQuery = useQuery(CityDocument, {
    variables: { code },
    skip: code.length === 0,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const city = cityQuery.data?.city;
  const group = chosen ?? (city ? defaultGroup(city) : 'LANDMARKS');

  const placesQuery = useQuery(CityPlacesDocument, {
    variables: { code, group },
    skip: !city,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const connection = placesQuery.data?.city.places;
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const more = useLoadMore(
    placesQuery.fetchMore as never,
    hasNextPage,
    connection?.pageInfo.endCursor,
  );

  const { refetch: refetchCity } = cityQuery;
  const { refetch: refetchPlaces } = placesQuery;
  const { refreshing, onRefresh } = useRefresh(async () => {
    await refetchCity();
    if (city) await refetchPlaces();
  });
  useOnReconnect(() => {
    if (!city) void refetchCity().catch(() => undefined);
  });

  const error = cityQuery.error && !city ? normalizeError(cityQuery.error) : null;
  const loadingLabel = t('city.loading');
  const title = city?.name ?? t('city.title');

  const placesEmpty = (() => {
    if (placesQuery.error && !connection) {
      return (
        <ApiErrorState
          testID="city-places-error"
          error={placesQuery.error}
          retrying={placesQuery.loading}
          onRetry={() => void refetchPlaces().catch(() => undefined)}
        />
      );
    }
    if (!connection)
      return <PlaceRowsSkeleton testID="city-places-skeleton" label={loadingLabel} />;
    return (
      <EmptyState
        testID="city-places-empty"
        tone="neutral"
        icon="map-marker-off-outline"
        title={t('city.groups.emptyTitle')}
        body={t('city.groups.emptyBody')}
      />
    );
  })();

  const pageEmpty = (() => {
    if (error?.code === 'NOT_FOUND' || code.length === 0) {
      return (
        <EmptyState
          testID="city-gone"
          tone="neutral"
          icon="city-variant-outline"
          title={t('city.notFound.title')}
          body={t('city.notFound.body')}
          action={{
            label: t('city.notFound.action'),
            onPress: () => router.push(routes.search()),
            variant: 'secondary',
          }}
        />
      );
    }
    if (cityQuery.error) {
      return (
        <ApiErrorState
          testID="city-error"
          error={cityQuery.error}
          retrying={cityQuery.loading}
          onRetry={() => void refetchCity().catch(() => undefined)}
        />
      );
    }
    return <CitySkeleton testID="city-skeleton" />;
  })();

  return (
    <>
      <Stack.Screen options={{ title }} />
      <Screen testID="screen-city" scroll={false} edges={['bottom']}>
        {city ? (
          <FlatList
            testID="city-places"
            data={connection?.edges ?? []}
            keyExtractor={(edge) => edge.node.id}
            refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
            onEndReached={() => void more.loadMore()}
            onEndReachedThreshold={0.5}
            contentContainerStyle={{
              gap: spacing.md,
              paddingTop: spacing.lg,
              paddingBottom: spacing.xl,
              flexGrow: 1,
            }}
            ListHeaderComponent={
              <View style={{ gap: spacing.lg, paddingBottom: spacing.xs }}>
                <CityHero city={city} />
                <CityBadgeArea city={city} />
                <View
                  testID="city-groups"
                  accessibilityRole="tablist"
                  style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm }}
                >
                  {city.placeGroups.map((info) => (
                    <Chip
                      key={info.group}
                      testID={`city-group-${info.group}`}
                      label={t('city.groups.chip', {
                        name: t(`city.groups.${info.group}`),
                        count: format.number(info.placesCount),
                      })}
                      selected={info.group === group}
                      onPress={() => setChosen(info.group)}
                    />
                  ))}
                </View>
              </View>
            }
            renderItem={({ item }) => (
              <PlaceRow
                testID={`city-place-${item.node.id}`}
                place={item.node}
                onPress={() => router.push(routes.place(item.node.id))}
              />
            )}
            ListEmptyComponent={placesEmpty}
            ListFooterComponent={
              <LoadMoreFooter
                testID="city-places-more"
                hasNextPage={hasNextPage && (connection?.edges.length ?? 0) > 0}
                loadingMore={more.loadingMore}
                moreError={more.moreError}
                onLoadMore={() => void more.loadMore()}
                moreLabel={t('city.groups.more')}
                errorTitle={t('city.groups.moreErrorTitle')}
                loading={
                  <PlaceRowsSkeleton testID="city-places-more-loading" label={loadingLabel} />
                }
              />
            }
          />
        ) : (
          <View style={{ flex: 1, justifyContent: 'center' }}>{pageEmpty}</View>
        )}
      </Screen>
    </>
  );
}

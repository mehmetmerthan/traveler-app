import { useQuery } from '@apollo/client/react';
import { Stack, useLocalSearchParams } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { LocationNotice } from '@/features/checkin/location-notice';
import { PlaceRowsSkeleton } from '@/features/places/place-row';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useLoadMore } from '@/features/system/use-load-more';
import { useOnReconnect } from '@/lib/connectivity';
import { openAppSettings } from '@/lib/permissions';
import { EmptyState, Screen, ThemedRefreshControl, useTheme } from '@/ui';

import { kindOfSlug } from './explore-kinds';
import { ExploreSectionDocument } from './explore-operations';
import { ExplorePlaceRow, SectionTitle } from './explore-parts';
import { NearbyOptIn } from './nearby-opt-in';
import { useExploreLocation } from './use-explore-position';

/**
 * The full list of one Explore section ("see all", EXP-5): the section's places in the server's
 * order, one cursor page at a time. The nearby list needs a position; without one it offers the
 * same optional way to turn nearby places on instead of asking the server.
 */
export function ExploreSectionScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { kind: slug } = useLocalSearchParams<{ kind?: string }>();
  const kind = kindOfSlug(slug);
  const geo = useExploreLocation();
  const needsPosition = kind === 'NEARBY';
  const position = geo.state.status === 'ready' ? geo.state.position : null;
  const waiting = geo.state.status === 'checking' || geo.state.status === 'locating';
  const skip = !kind || (needsPosition && !position) || (!needsPosition && waiting);

  const query = useQuery(ExploreSectionDocument, {
    variables: { kind: kind ?? 'POPULAR', ...(position ? { position } : {}) },
    skip,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const { refetch } = query;
  const connection = query.data?.exploreSection;
  const { refreshing, onRefresh } = useRefresh(refetch);
  const hasNextPage = connection?.pageInfo.hasNextPage ?? false;
  const more = useLoadMore(query.fetchMore as never, hasNextPage, connection?.pageInfo.endCursor);
  useOnReconnect(() => {
    if (!skip && !connection) void refetch().catch(() => undefined);
  });

  const title = kind ? t(`explore.sections.${kind}.title`) : t('explore.section.notFoundTitle');
  const loadingLabel = t('explore.loading');

  const empty = (() => {
    if (!kind) {
      return (
        <EmptyState
          testID="explore-section-gone"
          tone="neutral"
          icon="compass-off-outline"
          title={t('explore.section.notFoundTitle')}
          body={t('explore.section.notFoundBody')}
        />
      );
    }
    if (needsPosition && !position) {
      if (geo.state.status === 'off') {
        return (
          <NearbyOptIn
            testID="explore-nearby-opt-in"
            state={geo.state.permission}
            busy={geo.enabling}
            onEnable={() => void geo.enable()}
            onOpenSettings={() => void openAppSettings()}
          />
        );
      }
      if (geo.state.status === 'failed') {
        return (
          <LocationNotice
            testID="explore-location-problem"
            reason={geo.state.failure}
            onRetry={geo.retry}
          />
        );
      }
      return (
        <PlaceRowsSkeleton testID="explore-section-locating" label={t('checkin.nearby.locating')} />
      );
    }
    if (query.error && !connection) {
      return (
        <ApiErrorState
          testID="explore-section-error"
          error={query.error}
          retrying={query.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!connection) {
      return <PlaceRowsSkeleton testID="explore-section-skeleton" label={loadingLabel} />;
    }
    return (
      <EmptyState
        testID="explore-section-empty"
        tone="primary"
        icon="map-marker-off-outline"
        title={t(`explore.sections.${kind}.emptyTitle`)}
        body={t(`explore.sections.${kind}.empty`)}
      />
    );
  })();

  return (
    <>
      <Stack.Screen options={{ title }} />
      <Screen testID="screen-exploreSection" edges={['bottom']} scroll={false}>
        <FlatList
          testID="explore-section-list"
          data={connection?.edges ?? []}
          keyExtractor={(edge) => edge.node.place.id}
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
            kind && connection && connection.edges.length > 0 ? (
              <View style={{ paddingBottom: spacing.xs }}>
                <SectionTitle kind={kind} />
              </View>
            ) : undefined
          }
          renderItem={({ item }) =>
            kind ? <ExplorePlaceRow entry={item.node} kind={kind} /> : null
          }
          ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
          ListFooterComponent={
            <LoadMoreFooter
              testID="explore-section-more"
              hasNextPage={hasNextPage && (connection?.edges.length ?? 0) > 0}
              loadingMore={more.loadingMore}
              moreError={more.moreError}
              onLoadMore={() => void more.loadMore()}
              moreLabel={t('explore.section.more')}
              errorTitle={t('explore.section.moreErrorTitle')}
              loading={
                <PlaceRowsSkeleton testID="explore-section-more-loading" label={loadingLabel} />
              }
            />
          }
        />
      </Screen>
    </>
  );
}

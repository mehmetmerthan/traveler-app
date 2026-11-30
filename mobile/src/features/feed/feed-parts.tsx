import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { CheckInCardsSkeleton } from '@/features/checkin/check-in-card';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { ApiErrorState } from '@/features/system/api-error-state';
import { routes } from '@/lib/routes';
import { Button, Card, EmptyState, Icon, Text, useTheme } from '@/ui';

import type { HomeFeed } from './use-home-feed';

/** True when the viewer is known to follow somebody (the server's `followingCount`). */
export function followsSomeone(following: number | undefined): boolean {
  return following !== undefined && following > 0;
}

/** True only when the server said the viewer follows nobody; an unknown count never shows guidance. */
export function followsNobody(following: number | undefined): boolean {
  return following === 0;
}

/**
 * The compact guidance above a feed that has cards but whose viewer follows nobody (FEED-8): the
 * feed always holds the viewer's own check-ins, so the empty state alone would never reach them.
 * It reuses the empty state's copy and its way into search.
 */
export function FeedDiscoverCard() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  return (
    <Card testID="feed-discover-card" padding="md" style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <Icon name="account-search-outline" size="lg" color="primary" />
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text variant="bodyStrong">{t('feed.discover.title')}</Text>
          <Text variant="caption" color="textSecondary">
            {t('feed.discover.body')}
          </Text>
        </View>
      </View>
      <Button
        testID="feed-discover-card-action"
        label={t('feed.discover.action')}
        icon="account-search-outline"
        variant="secondary"
        size="sm"
        onPress={() => router.push(routes.search())}
      />
    </Card>
  );
}

/**
 * What the feed shows when it has no cards: a skeleton while the first page loads, the error (or
 * offline) panel with a safe retry, or one of two designed empty states. A viewer who follows
 * nobody is invited to find people (FEED-8); a viewer whose followees have not checked in yet is
 * told the feed is quiet and invited to check in. `following` is the server's `followingCount`.
 */
export function FeedEmpty({
  feed,
  following,
  onRetry,
}: {
  feed: HomeFeed;
  /** `followingCount` of the viewer's profile; `undefined` while it is not known. */
  following: number | undefined;
  onRetry: () => void;
}) {
  const { t } = useTranslation();
  if (feed.error) {
    return (
      <ApiErrorState
        testID="feed-error"
        error={feed.error}
        retrying={feed.loading}
        onRetry={onRetry}
      />
    );
  }
  if (!feed.loaded) {
    return <CheckInCardsSkeleton testID="feed-skeleton" label={t('feed.loading')} count={2} />;
  }
  if (followsSomeone(following)) {
    return (
      <EmptyState
        testID="feed-quiet"
        icon="map-marker-path"
        title={t('feed.quiet.title')}
        body={t('feed.quiet.body')}
        action={{
          label: t('feed.quiet.action'),
          icon: 'map-marker-check-outline',
          onPress: () => router.push(routes.newCheckIn),
        }}
      />
    );
  }
  return (
    <>
      <EmptyState
        testID="feed-discover"
        icon="account-search-outline"
        title={t('feed.discover.title')}
        body={t('feed.discover.body')}
        action={{
          label: t('feed.discover.action'),
          icon: 'account-search-outline',
          onPress: () => router.push(routes.search()),
        }}
      />
      <Button
        testID="feed-discover-places"
        label={t('shell.discoverPlaces')}
        icon="compass-outline"
        variant="secondary"
        onPress={() => router.push(routes.explore)}
      />
    </>
  );
}

/** Under the loaded cards: the next page loading, its retry, or the "Show more" button. */
export function FeedFooter({ feed }: { feed: HomeFeed }) {
  const { t } = useTranslation();
  return (
    <LoadMoreFooter
      testID="feed-more"
      hasNextPage={feed.hasNextPage && feed.items.length > 0}
      loadingMore={feed.loadingMore}
      moreError={feed.moreError}
      onLoadMore={() => void feed.loadMore()}
      moreLabel={t('feed.more')}
      errorTitle={t('feed.moreErrorTitle')}
      loading={
        <CheckInCardsSkeleton testID="feed-more-loading" label={t('feed.loading')} count={1} />
      }
    />
  );
}

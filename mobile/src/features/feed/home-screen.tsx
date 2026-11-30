import { useCallback } from 'react';
import { FlatList, View } from 'react-native';

import { ChallengesEntry } from '@/features/challenges/challenges-entry';
import { CheckInCard } from '@/features/checkin/check-in-card';
import { NotificationBell } from '@/features/notifications/notification-bell';
import { useUnreadNotificationCount } from '@/features/notifications/use-unread-count';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { useOwnProfile } from '@/features/profile/use-own-profile';
import { CheckInCardFooter } from '@/features/social/check-in-card-footer';
import { useOpenProfile } from '@/features/social/use-open-profile';
import { useRefresh } from '@/features/system/data-state';
import { useOnReconnect } from '@/lib/connectivity';
import { Screen, ScreenHeader, ThemedRefreshControl, useTheme } from '@/ui';

import { FeedDiscoverCard, FeedEmpty, FeedFooter, followsNobody } from './feed-parts';
import { useHomeFeed } from './use-home-feed';

/**
 * Home tab (FEED-1 to FEED-8): the wordmark with the notification bell, the Challenges entry and
 * the feed of check-in cards. Cursor pages load as the list nears its end; pull to refresh and
 * coming back to the tab merge the newest page in without a jump. Each card opens the author's
 * profile (header), the place (place line) and the check-in (caption, comments), and carries the
 * like control and the counts. The list is virtualized: the header and the empty states are part
 * of the list.
 */
export function HomeScreen() {
  const { spacing } = useTheme();
  const feed = useHomeFeed();
  const profile = useOwnProfile();
  const openProfile = useOpenProfile();
  const { refetch: refetchFeed, loaded } = feed;
  const { refetch: refetchProfile } = profile;
  const { refetch: refetchUnread } = useUnreadNotificationCount();

  const refetchAll = useCallback(
    () =>
      Promise.all([
        refetchFeed(),
        refetchProfile().catch(() => undefined),
        // The bell's count: coming back from the notification center updates it.
        refetchUnread().catch(() => undefined),
      ]),
    [refetchFeed, refetchProfile, refetchUnread],
  );
  const { refreshing, onRefresh } = useRefresh(refetchAll);
  // A check-in made or a person followed on another screen shows up when the tab is seen again.
  useRefetchOnRefocus(() => void refetchAll().catch(() => undefined));
  useOnReconnect(() => {
    if (!loaded) void refetchFeed().catch(() => undefined);
  });

  return (
    <Screen edges={['top']} scroll={false} testID="screen-home">
      <FlatList
        testID="feed-list"
        data={feed.items}
        keyExtractor={(item) => item.id}
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
        onEndReached={() => void feed.loadMore()}
        onEndReachedThreshold={0.5}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={{ gap: spacing.md, paddingBottom: spacing.xl }}
        ListHeaderComponent={
          <View style={{ gap: spacing.lg, paddingBottom: spacing.sm }}>
            <ScreenHeader title="Gezgin" variant="display" trailing={<NotificationBell />} />
            <ChallengesEntry />
            {feed.items.length > 0 && followsNobody(profile.account?.profile.followingCount) ? (
              <FeedDiscoverCard />
            ) : null}
          </View>
        }
        renderItem={({ item }) => (
          <CheckInCard
            checkIn={item}
            testID={`feed-check-in-${item.id}`}
            onPressAuthor={() => openProfile(item.author.id)}
            footer={<CheckInCardFooter checkIn={item} testID={`feed-check-in-${item.id}`} />}
          />
        )}
        ListEmptyComponent={
          <View style={{ gap: spacing.md }}>
            <FeedEmpty
              feed={feed}
              following={profile.account?.profile.followingCount}
              onRetry={() => void refetchAll().catch(() => undefined)}
            />
          </View>
        }
        ListFooterComponent={<FeedFooter feed={feed} />}
      />
    </Screen>
  );
}

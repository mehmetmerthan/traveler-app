import { router } from 'expo-router';
import { useCallback, type ReactElement } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { monthLabel } from '@/features/badges/badge-presentation';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { useOwnProfile } from '@/features/profile/use-own-profile';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import type { LeaderboardAudience, LeaderboardPeriod } from '@/graphql/graphql';
import { useOnReconnect } from '@/lib/connectivity';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  EmptyState,
  Screen,
  ScreenHeader,
  SegmentedControl,
  Text,
  ThemedRefreshControl,
  useTheme,
} from '@/ui';

import {
  isOwnEntry,
  LeaderboardRow,
  LeaderboardSkeleton,
  Podium,
  ViewerRow,
} from './leaderboard-row';
import { useLeaderboardView } from './leaderboard-view';
import { useLeaderboard } from './use-leaderboard';

/** How many places the podium shows (LDB-5); it is presentation, the ranks come from the server. */
const podiumPlaces = 3;

/**
 * Friends board with nobody on it. Whether the viewer follows anybody decides the wording: with no
 * follows the way forward is to find people, otherwise the friends simply have no points yet. The
 * count is read from the viewer's own profile only here, when the list is empty.
 */
function FriendsEmpty({ period }: { period: LeaderboardPeriod }) {
  const { t } = useTranslation();
  const { account } = useOwnProfile();
  const followsNobody = account?.profile.followingCount === 0;
  if (followsNobody) {
    return (
      <EmptyState
        testID="leaderboard-empty-no-friends"
        tone="primary"
        icon="account-group-outline"
        title={t('leaderboard.empty.noFriends.title')}
        body={t('leaderboard.empty.noFriends.body')}
        action={{
          label: t('leaderboard.empty.noFriends.action'),
          onPress: () => router.push(routes.search()),
          icon: 'magnify',
        }}
      />
    );
  }
  return (
    <EmptyState
      testID="leaderboard-empty-friends-quiet"
      tone="primary"
      icon="account-group-outline"
      title={t(`leaderboard.empty.friendsQuiet.${period}.title`)}
      body={t(`leaderboard.empty.friendsQuiet.${period}.body`)}
    />
  );
}

function EmptyBoard({
  audience,
  period,
}: {
  audience: LeaderboardAudience;
  period: LeaderboardPeriod;
}) {
  const { t } = useTranslation();
  if (audience === 'FRIENDS') return <FriendsEmpty period={period} />;
  if (period === 'THIS_MONTH') {
    return (
      <EmptyState
        testID="leaderboard-empty-month"
        tone="accent"
        icon="calendar-month-outline"
        title={t('leaderboard.empty.month.title')}
        body={t('leaderboard.empty.month.body')}
        action={{
          label: t('leaderboard.empty.month.action'),
          onPress: () => router.push(routes.newCheckIn),
          icon: 'plus',
        }}
      />
    );
  }
  return (
    <EmptyState
      testID="leaderboard-empty"
      tone="neutral"
      icon="trophy-outline"
      title={t('leaderboard.empty.generic.title')}
      body={t('leaderboard.empty.generic.body')}
    />
  );
}

/**
 * Leaderboard tab (PRD 21, BR-10): one view at a time, chosen with the audience and period
 * controls above the list and remembered on this device. The podium shows the server's ranks 1 to
 * 3, rows follow with rank, avatar, name, points and the special achievement badge, and the
 * viewer's own place is pinned under the list when their row is not on the loaded pages.
 */
export function LeaderboardScreen() {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const { view, ready, setView } = useLeaderboardView();
  const board = useLeaderboard(view, ready);
  const { refetch } = board;
  const refetchBoard = useCallback(() => refetch(), [refetch]);
  const { refreshing, onRefresh } = useRefresh(refetchBoard);
  useRefetchOnRefocus(() => {
    if (ready) void refetch().catch(() => undefined);
  });
  useOnReconnect(() => {
    if (ready && !board.loaded) void refetch().catch(() => undefined);
  });

  const loadingLabel = t('leaderboard.loading');
  const podium = board.entries.filter((entry) => entry.rank <= podiumPlaces);
  const rows = board.entries.filter((entry) => entry.rank > podiumPlaces);
  const viewerOnPage = board.entries.some(isOwnEntry);
  const showViewerRow = board.loaded && board.viewer !== null && !viewerOnPage;
  const month = monthLabel(board.month, format.lang);

  const header: ReactElement = (
    <View style={{ gap: spacing.md, paddingBottom: spacing.md }}>
      {board.loaded ? (
        <Text variant="caption" color="textSecondary" testID="leaderboard-caption">
          {view.period === 'THIS_MONTH' && month
            ? t('leaderboard.caption.THIS_MONTH', { month })
            : t(`leaderboard.caption.${view.period}`)}
        </Text>
      ) : null}
      <Podium entries={podium} />
    </View>
  );

  const empty = (() => {
    if (board.error) {
      return (
        <ApiErrorState
          testID="leaderboard-error"
          error={board.error}
          retrying={board.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!board.loaded) {
      return <LeaderboardSkeleton testID="leaderboard-skeleton" label={loadingLabel} />;
    }
    return <EmptyBoard audience={view.audience} period={view.period} />;
  })();

  return (
    <Screen edges={['top']} scroll={false} testID="screen-leaderboard">
      <ScreenHeader title={t('nav.leaderboard')} />
      <View style={{ gap: spacing.sm, paddingBottom: spacing.md }}>
        <SegmentedControl<LeaderboardAudience>
          testID="leaderboard-audience"
          accessibilityLabel={t('leaderboard.audience.label')}
          value={view.audience}
          onChange={(audience) => setView({ audience })}
          options={[
            { value: 'GLOBAL', label: t('leaderboard.audience.GLOBAL') },
            { value: 'FRIENDS', label: t('leaderboard.audience.FRIENDS') },
          ]}
        />
        <SegmentedControl<LeaderboardPeriod>
          testID="leaderboard-period"
          accessibilityLabel={t('leaderboard.period.label')}
          value={view.period}
          onChange={(period) => setView({ period })}
          options={[
            { value: 'THIS_MONTH', label: t('leaderboard.period.THIS_MONTH') },
            { value: 'ALL_TIME', label: t('leaderboard.period.ALL_TIME') },
          ]}
        />
      </View>
      <FlatList
        testID="leaderboard-list"
        style={{ flex: 1 }}
        data={rows}
        keyExtractor={(entry) => entry.user.id}
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
        onEndReached={() => void board.loadMore()}
        onEndReachedThreshold={0.5}
        contentContainerStyle={{ gap: spacing.sm, paddingBottom: spacing.lg, flexGrow: 1 }}
        ListHeaderComponent={board.entries.length > 0 ? header : undefined}
        renderItem={({ item }) => (
          <LeaderboardRow entry={item} testID={`leaderboard-row-${item.rank}`} />
        )}
        ListEmptyComponent={
          board.entries.length === 0 ? (
            <View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>
          ) : undefined
        }
        ListFooterComponent={
          <LoadMoreFooter
            testID="leaderboard-more"
            hasNextPage={board.hasNextPage && board.entries.length > 0}
            loadingMore={board.loadingMore}
            moreError={board.moreError}
            onLoadMore={() => void board.loadMore()}
            moreLabel={t('leaderboard.more')}
            errorTitle={t('leaderboard.moreErrorTitle')}
            loading={
              <LeaderboardSkeleton
                testID="leaderboard-more-loading"
                label={loadingLabel}
                podium={false}
              />
            }
          />
        }
      />
      {showViewerRow && board.viewer ? (
        <View style={{ paddingVertical: spacing.sm }}>
          <ViewerRow viewer={board.viewer} period={view.period} />
        </View>
      ) : null}
    </Screen>
  );
}

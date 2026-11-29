import { Stack } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useOnReconnect } from '@/lib/connectivity';
import { EmptyState, Screen, ThemedRefreshControl, useTheme } from '@/ui';

import { LoadMoreFooter } from './load-more-footer';
import { RequestActions } from './request-actions';
import { useFollowRequests } from './use-follow-requests';
import { useOpenProfile } from './use-open-profile';
import { UserRow, UserRowsSkeleton } from './user-row';

/**
 * Incoming follow requests (FLW-3, BR-12.3): newest first, paged by cursor, each with Accept and
 * Reject. An answered request leaves the list and the badge count on the profile is asked again,
 * both from the server's answer (the cache update lives in `follow-cache`). The list refreshes
 * whenever the screen is focused again.
 */
export function FollowRequestsScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const openProfile = useOpenProfile();
  const requests = useFollowRequests();
  const { refetch } = requests;
  const { refreshing, onRefresh } = useRefresh(refetch);
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  useOnReconnect(() => {
    if (!requests.loaded) void refetch().catch(() => undefined);
  });
  const loadingLabel = t('social.requests.loading');

  const empty = (() => {
    if (requests.error) {
      return (
        <ApiErrorState
          testID="requests-error"
          error={requests.error}
          retrying={requests.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!requests.loaded) {
      return <UserRowsSkeleton testID="requests-skeleton" label={loadingLabel} />;
    }
    return (
      <EmptyState
        testID="requests-empty"
        tone="primary"
        icon="account-clock-outline"
        title={t('social.requests.emptyTitle')}
        body={t('social.requests.emptyBody')}
      />
    );
  })();

  return (
    <>
      <Stack.Screen options={{ title: t('shell.followRequests') }} />
      <Screen testID="screen-followRequests" edges={['bottom']} scroll={false}>
        <FlatList
          testID="requests-list"
          data={requests.items}
          keyExtractor={(request) => request.user.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void requests.loadMore()}
          onEndReachedThreshold={0.5}
          contentContainerStyle={{
            gap: spacing.md,
            paddingTop: spacing.lg,
            paddingBottom: spacing.xl,
            flexGrow: 1,
          }}
          renderItem={({ item }) => (
            <UserRow
              testID={`request-${item.user.id}`}
              user={item.user}
              onPress={() => openProfile(item.user.id)}
              footer={
                <RequestActions
                  testID={`request-${item.user.id}-actions`}
                  user={item.user}
                  onGone={() => void refetch().catch(() => undefined)}
                />
              }
            />
          )}
          ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
          ListFooterComponent={
            <LoadMoreFooter
              testID="requests-more"
              hasNextPage={requests.hasNextPage && requests.items.length > 0}
              loadingMore={requests.loadingMore}
              moreError={requests.moreError}
              onLoadMore={() => void requests.loadMore()}
              moreLabel={t('social.requests.more')}
              errorTitle={t('social.requests.moreErrorTitle')}
              loading={
                <UserRowsSkeleton testID="requests-more-loading" label={loadingLabel} count={2} />
              }
            />
          }
        />
      </Screen>
    </>
  );
}

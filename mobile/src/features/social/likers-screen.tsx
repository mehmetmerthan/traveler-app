import { Stack } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { CheckInGone } from '@/features/checkin/check-in-detail-screen';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { useOnReconnect } from '@/lib/connectivity';
import { EmptyState, Screen, ThemedRefreshControl, useTheme } from '@/ui';

import { LoadMoreFooter } from './load-more-footer';
import { useLikers } from './use-likers';
import { useOpenProfile } from './use-open-profile';
import { UserRow, UserRowsSkeleton } from './user-row';

/**
 * Likers (FEED-3): the people who liked a check-in, most recent like first, paged by cursor.
 * Each row opens the person's profile. A check-in that is deleted or hidden (`NOT_FOUND`) is the
 * same designed "not available" state as on the detail.
 */
export function LikersScreen({ checkInId }: { checkInId: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const openProfile = useOpenProfile();
  const likers = useLikers(checkInId);
  const { refreshing, onRefresh } = useRefresh(likers.refetch);
  const { refetch } = likers;
  useOnReconnect(() => {
    if (!likers.loaded) void refetch().catch(() => undefined);
  });
  const gone = !!likers.error && normalizeError(likers.error).code === 'NOT_FOUND';

  const empty = (() => {
    if (gone) {
      return (
        <CheckInGone
          testID="likers-gone"
          title={t('checkin.detail.gone.title')}
          body={t('checkin.detail.gone.body')}
          action={t('checkin.detail.gone.action')}
        />
      );
    }
    if (likers.error) {
      return (
        <ApiErrorState
          testID="likers-error"
          error={likers.error}
          retrying={likers.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!likers.loaded) {
      return <UserRowsSkeleton testID="likers-skeleton" label={t('social.likers.loading')} />;
    }
    return (
      <EmptyState
        testID="likers-empty"
        tone="accent"
        icon="heart-outline"
        title={t('social.likers.emptyTitle')}
        body={t('social.likers.emptyBody')}
      />
    );
  })();

  return (
    <>
      <Stack.Screen options={{ title: t('social.likers.title') }} />
      <Screen testID="screen-likers" edges={['bottom']} scroll={false}>
        <FlatList
          testID="likers-list"
          data={likers.items}
          keyExtractor={(user) => user.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void likers.loadMore()}
          onEndReachedThreshold={0.5}
          contentContainerStyle={{
            gap: spacing.md,
            paddingTop: spacing.lg,
            paddingBottom: spacing.xl,
            flexGrow: 1,
          }}
          renderItem={({ item }) => (
            <UserRow testID={`liker-${item.id}`} user={item} onPress={() => openProfile(item.id)} />
          )}
          ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
          ListFooterComponent={
            <LoadMoreFooter
              testID="likers-more"
              hasNextPage={likers.hasNextPage && likers.items.length > 0}
              loadingMore={likers.loadingMore}
              moreError={likers.moreError}
              onLoadMore={() => void likers.loadMore()}
              moreLabel={t('social.likers.more')}
              errorTitle={t('social.likers.moreErrorTitle')}
              loading={
                <UserRowsSkeleton
                  testID="likers-more-loading"
                  label={t('social.likers.loading')}
                  count={2}
                />
              }
            />
          }
        />
      </Screen>
    </>
  );
}

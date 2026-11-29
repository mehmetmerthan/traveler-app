import { Stack } from 'expo-router';
import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useErrorMessage } from '@/lib/api';
import { useOnReconnect } from '@/lib/connectivity';
import { Button, EmptyState, Screen, ThemedRefreshControl, useTheme, useToast } from '@/ui';

import { NotificationRow, NotificationRowsSkeleton } from './notification-row';
import { PushOptIn } from './push-opt-in';
import { useMarkAllNotificationsRead, useOpenNotification } from './use-notification-actions';
import { useNotifications } from './use-notifications';
import { useUnreadNotificationCount } from './use-unread-count';

/**
 * The notification center (NTF-1 to NTF-6): newest first, paged by cursor. A tap marks the
 * notification read and opens what it is about; "Mark all as read" is enabled by the server's
 * unread count, never by the length of the list. The list and the bell count are asked again
 * whenever the screen is focused again, on pull to refresh and when a push arrives.
 */
export function NotificationsScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const toast = useToast();
  const message = useErrorMessage();
  const notifications = useNotifications();
  const unread = useUnreadNotificationCount();
  const open = useOpenNotification();
  const { markAll, marking } = useMarkAllNotificationsRead();
  const { refetch: refetchList } = notifications;
  const { refetch: refetchCount } = unread;

  const refetchAll = useCallback(
    () => Promise.all([refetchList(), refetchCount().catch(() => undefined)]),
    [refetchList, refetchCount],
  );
  const { refreshing, onRefresh } = useRefresh(refetchAll);
  useRefetchOnRefocus(() => void refetchAll().catch(() => undefined));
  useOnReconnect(() => {
    if (!notifications.loaded) void refetchAll().catch(() => undefined);
  });
  // The server's count decides; a row that is visibly unread also keeps the action available when
  // the count could not be loaded.
  const hasUnread = unread.count > 0 || notifications.items.some((item) => !item.isRead);
  const loadingLabel = t('notifications.loading');

  async function onMarkAll() {
    try {
      await markAll();
    } catch (failure) {
      toast.show({ message: message(failure), tone: 'error' });
    }
  }

  const empty = (() => {
    if (notifications.error) {
      return (
        <ApiErrorState
          testID="notifications-error"
          error={notifications.error}
          retrying={notifications.loading}
          onRetry={() => void refetchAll().catch(() => undefined)}
        />
      );
    }
    if (!notifications.loaded) {
      return <NotificationRowsSkeleton testID="notifications-skeleton" label={loadingLabel} />;
    }
    return (
      <EmptyState
        testID="notifications-empty"
        tone="primary"
        icon="bell-outline"
        title={t('notifications.emptyTitle')}
        body={t('notifications.emptyBody')}
      />
    );
  })();

  return (
    <>
      <Stack.Screen options={{ title: t('shell.notifications') }} />
      <Screen testID="screen-notifications" edges={['bottom']} scroll={false}>
        <FlatList
          testID="notifications-list"
          data={notifications.items}
          keyExtractor={(item) => item.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void notifications.loadMore()}
          onEndReachedThreshold={0.5}
          contentContainerStyle={{
            gap: spacing.md,
            paddingTop: spacing.md,
            paddingBottom: spacing.xl,
            flexGrow: 1,
          }}
          ListHeaderComponent={
            <View style={{ gap: spacing.md }}>
              <PushOptIn />
              {notifications.items.length > 0 ? (
                <View style={{ alignItems: 'flex-end' }}>
                  <Button
                    testID="notifications-mark-all"
                    label={t('notifications.markAllRead')}
                    icon="check-all"
                    variant="ghost"
                    size="sm"
                    loading={marking}
                    disabled={!hasUnread}
                    onPress={() => void onMarkAll()}
                  />
                </View>
              ) : null}
            </View>
          }
          renderItem={({ item }) => (
            <NotificationRow
              testID={`notification-${item.id}`}
              notification={item}
              onPress={() => open(item)}
            />
          )}
          ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
          ListFooterComponent={
            <LoadMoreFooter
              testID="notifications-more"
              hasNextPage={notifications.hasNextPage && notifications.items.length > 0}
              loadingMore={notifications.loadingMore}
              moreError={notifications.moreError}
              onLoadMore={() => void notifications.loadMore()}
              moreLabel={t('notifications.more')}
              errorTitle={t('notifications.moreErrorTitle')}
              loading={
                <NotificationRowsSkeleton
                  testID="notifications-more-loading"
                  label={loadingLabel}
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

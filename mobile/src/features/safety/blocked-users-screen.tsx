import { Stack } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { UserRow, UserRowsSkeleton, userName } from '@/features/social/user-row';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useErrorMessage } from '@/lib/api';
import { useOnReconnect } from '@/lib/connectivity';
import {
  Button,
  Dialog,
  EmptyState,
  Notice,
  Screen,
  Text,
  ThemedRefreshControl,
  useTheme,
  useToast,
} from '@/ui';

import { useBlockActions } from './use-block-actions';
import { useBlockedUsers, type BlockedUserData } from './use-blocked-users';

/**
 * Blocked users (BR-12.9), reached from Settings: the people the viewer blocked, most recent
 * first, with their basic identity only (there is no profile to open). Each row has "Unblock"
 * behind a confirmation. Nothing is restored by it. `NOT_FOUND` (unknown, suspended, or the other
 * side blocked the viewer) is one neutral "no longer available" line and the row leaves, so the
 * answer never says why. States: skeleton, error with retry (offline included), empty, paging.
 */
export function BlockedUsersScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const blocked = useBlockedUsers();
  const { run, pending } = useBlockActions();
  const { refetch } = blocked;
  const { refreshing, onRefresh } = useRefresh(refetch);
  const [asking, setAsking] = useState<BlockedUserData | null>(null);
  const [failure, setFailure] = useState<unknown>(null);
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  useOnReconnect(() => {
    if (!blocked.loaded) void refetch().catch(() => undefined);
  });

  const confirm = async () => {
    if (!asking) return;
    const person = asking;
    const result = await run('unblock', person.id);
    if (result.ok) {
      setAsking(null);
      toast.show({
        message: t('safety.blocked.unblocked', { name: userName(person) }),
        tone: 'success',
      });
    } else if (result.skipped) {
      return;
    } else if (result.code === 'NOT_FOUND') {
      setAsking(null);
      toast.show({ message: t('safety.blocked.gone'), tone: 'info' });
    } else {
      setFailure(result.error);
    }
  };

  const loadingLabel = t('safety.blocked.loading');
  const empty = (() => {
    if (blocked.error) {
      return (
        <ApiErrorState
          testID="blocked-error"
          error={blocked.error}
          retrying={blocked.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!blocked.loaded) return <UserRowsSkeleton testID="blocked-skeleton" label={loadingLabel} />;
    return (
      <EmptyState
        testID="blocked-empty"
        icon="account-cancel-outline"
        title={t('settings.blocked.title')}
        body={t('settings.blocked.body')}
      />
    );
  })();

  return (
    <>
      <Stack.Screen options={{ title: t('screens.settingsBlocked.title') }} />
      <Screen testID="screen-settingsBlocked" edges={['bottom']} scroll={false}>
        <FlatList
          testID="blocked-list"
          data={blocked.items}
          keyExtractor={(person) => person.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void blocked.loadMore()}
          onEndReachedThreshold={0.5}
          contentContainerStyle={{
            gap: spacing.md,
            paddingTop: spacing.lg,
            paddingBottom: spacing.xl,
            flexGrow: 1,
          }}
          ListHeaderComponent={
            blocked.items.length > 0 ? (
              <Text variant="body" color="textSecondary" testID="blocked-intro">
                {t('safety.blocked.intro')}
              </Text>
            ) : undefined
          }
          renderItem={({ item }) => (
            <UserRow
              testID={`blocked-${item.id}`}
              user={item}
              trailing={
                <Button
                  testID={`blocked-${item.id}-unblock`}
                  label={t('safety.blocked.unblock')}
                  accessibilityLabel={t('safety.blocked.unblockLabel', { name: userName(item) })}
                  variant="secondary"
                  size="sm"
                  disabled={pending !== null}
                  onPress={() => {
                    setFailure(null);
                    setAsking(item);
                  }}
                />
              }
            />
          )}
          ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
          ListFooterComponent={
            <LoadMoreFooter
              testID="blocked-more"
              hasNextPage={blocked.hasNextPage && blocked.items.length > 0}
              loadingMore={blocked.loadingMore}
              moreError={blocked.moreError}
              onLoadMore={() => void blocked.loadMore()}
              moreLabel={t('safety.blocked.more')}
              errorTitle={t('safety.blocked.moreErrorTitle')}
              loading={
                <UserRowsSkeleton testID="blocked-more-loading" label={loadingLabel} count={2} />
              }
            />
          }
        />
      </Screen>
      <Dialog
        testID="unblock-dialog"
        visible={asking !== null}
        title={t('safety.blocked.dialogTitle', { name: asking ? userName(asking) : '' })}
        message={t('safety.blocked.dialogBody')}
        confirmLabel={t('safety.blocked.dialogConfirm')}
        cancelLabel={t('safety.blocked.dialogCancel')}
        loading={pending === 'unblock'}
        onConfirm={() => void confirm()}
        onCancel={() => setAsking(null)}
      >
        {failure ? (
          <Notice
            testID="unblock-error"
            tone="danger"
            title={t('safety.blocked.failedTitle')}
            body={errorMessage(failure)}
          />
        ) : null}
      </Dialog>
    </>
  );
}

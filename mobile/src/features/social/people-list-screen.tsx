import { Stack } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { useOnReconnect } from '@/lib/connectivity';
import {
  Dialog,
  EmptyState,
  IconButton,
  Screen,
  ThemedRefreshControl,
  useTheme,
  useToast,
} from '@/ui';

import { FollowButton } from './follow-button';
import { LoadMoreFooter } from './load-more-footer';
import { useFollowActions } from './use-follow-actions';
import { useOpenProfile } from './use-open-profile';
import { usePeople, type PeopleKind } from './use-people';
import { UserRow, UserRowsSkeleton, userName, type UserRowData } from './user-row';

/** Removes a follower from the viewer's own followers list, after asking (BR-12.4). */
function RemoveFollowerButton({ user, testID }: { user: UserRowData; testID: string }) {
  const { t } = useTranslation();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const { run, pending } = useFollowActions();
  const [asking, setAsking] = useState(false);
  const name = userName(user);

  const confirm = async () => {
    setAsking(false);
    const result = await run('removeFollower', user.id);
    if (result.ok) toast.show({ message: t('social.people.removed', { name }), tone: 'success' });
    else if (!result.skipped) toast.show({ message: errorMessage(result.error), tone: 'error' });
  };

  return (
    <>
      <IconButton
        testID={testID}
        icon="account-remove-outline"
        label={t('social.people.removeLabel', { name })}
        disabled={pending !== null}
        onPress={() => setAsking(true)}
      />
      {asking ? (
        <Dialog
          visible
          testID={`${testID}-confirm`}
          title={t('social.people.removeTitle', { name })}
          message={t('social.people.removeBody')}
          confirmLabel={t('social.people.removeConfirm')}
          cancelLabel={t('social.follow.keep')}
          destructive
          onConfirm={() => void confirm()}
          onCancel={() => setAsking(false)}
        />
      ) : null}
    </>
  );
}

/**
 * Followers and Following (FLW-4, FLW-5): paged `UserRow`s with a follow button for every person
 * but the viewer, and "Remove" on the viewer's own followers. The list of a private account the
 * viewer may not see arrives empty with `isContentHidden`, and shows a designed notice instead
 * of "nobody yet"; the client does not work that out itself (API_CONTRACT 7).
 */
export function PeopleListScreen({ kind, userId }: { kind: PeopleKind; userId: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const openProfile = useOpenProfile();
  const people = usePeople(kind, userId);
  const { refetch } = people;
  const { refreshing, onRefresh } = useRefresh(refetch);
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  useOnReconnect(() => {
    if (!people.loaded) void refetch().catch(() => undefined);
  });
  const gone = !!people.error && normalizeError(people.error).code === 'NOT_FOUND';
  const title = kind === 'followers' ? t('shell.followers') : t('shell.following');
  const loadingLabel = t('social.people.loading');
  const canRemove = kind === 'followers' && people.isSelf;

  const empty = (() => {
    if (gone) {
      return (
        <EmptyState
          testID="people-gone"
          tone="neutral"
          icon="account-off-outline"
          title={t('social.profile.goneTitle')}
          body={t('social.profile.goneBody')}
        />
      );
    }
    if (people.error) {
      return (
        <ApiErrorState
          testID="people-error"
          error={people.error}
          retrying={people.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!people.loaded) return <UserRowsSkeleton testID="people-skeleton" label={loadingLabel} />;
    if (people.hidden) {
      return (
        <EmptyState
          testID="people-hidden"
          tone="accent"
          icon="lock-outline"
          title={t('social.people.hiddenTitle')}
          body={t('social.people.hiddenBody')}
        />
      );
    }
    return (
      <EmptyState
        testID="people-empty"
        tone="primary"
        icon="account-group-outline"
        title={t(`social.people.${kind}.emptyTitle`)}
        body={t(`social.people.${kind}.emptyBody`)}
      />
    );
  })();

  return (
    <>
      <Stack.Screen options={{ title }} />
      <Screen testID={`screen-${kind}`} edges={['bottom']} scroll={false}>
        <FlatList
          testID="people-list"
          data={people.items}
          keyExtractor={(user) => user.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void people.loadMore()}
          onEndReachedThreshold={0.5}
          contentContainerStyle={{
            gap: spacing.md,
            paddingTop: spacing.lg,
            paddingBottom: spacing.xl,
            flexGrow: 1,
          }}
          renderItem={({ item }) => (
            <UserRow
              testID={`person-${item.id}`}
              user={item}
              onPress={() => openProfile(item.id)}
              trailing={
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}>
                  <FollowButton testID={`person-${item.id}-follow`} user={item} size="sm" />
                  {canRemove ? (
                    <RemoveFollowerButton testID={`person-${item.id}-remove`} user={item} />
                  ) : null}
                </View>
              }
            />
          )}
          ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
          ListFooterComponent={
            <LoadMoreFooter
              testID="people-more"
              hasNextPage={people.hasNextPage && people.items.length > 0}
              loadingMore={people.loadingMore}
              moreError={people.moreError}
              onLoadMore={() => void people.loadMore()}
              moreLabel={t('social.people.more')}
              errorTitle={t('social.people.moreErrorTitle')}
              loading={
                <UserRowsSkeleton testID="people-more-loading" label={loadingLabel} count={2} />
              }
            />
          }
        />
      </Screen>
    </>
  );
}

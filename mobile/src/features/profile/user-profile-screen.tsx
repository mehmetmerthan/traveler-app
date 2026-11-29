import { useQuery } from '@apollo/client/react';
import { Redirect, router, Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useSession } from '@/features/auth/session-store';
import { CheckInCard } from '@/features/checkin/check-in-card';
import { JournalEmpty, JournalFooter } from '@/features/checkin/journal-parts';
import { useUserCheckIns } from '@/features/checkin/use-user-check-ins';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { FollowButton } from '@/features/social/follow-button';
import { UserProfileDocument } from '@/features/social/follow-operations';
import { RequestActions } from '@/features/social/request-actions';
import { userName } from '@/features/social/user-row';
import { DataState, useRefresh } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { routes } from '@/lib/routes';
import {
  ActionSheet,
  Card,
  EmptyState,
  IconButton,
  Screen,
  Tabs,
  Tag,
  Text,
  ThemedRefreshControl,
  useTheme,
} from '@/ui';

import { ProfileHeader } from './profile-header';
import { ProfileOverview } from './profile-overview';
import { ProfileSkeleton } from './profile-screen';

type ProfileTab = 'overview' | 'checkIns';

/**
 * Another traveler's profile (OPR-1 to OPR-3, PRV-3). Everything about the relationship comes
 * from the server: `viewerRelationship` drives the follow button, `followsViewer` the "Follow
 * back" wording and the "Follows you" tag, `hasRequestedViewer` the inline accept and reject, and
 * `isContentHidden` swaps the content for the private-account notice while the basic profile and
 * the counts stay (API_CONTRACT 7). An unknown, blocked or suspended user is `NOT_FOUND` and gets
 * a designed "not available" state. The viewer's own id goes to the own profile tab.
 */
export function UserProfileScreen({ userId }: { userId: string }) {
  const { userId: viewerId } = useSession();
  if (userId === viewerId) return <Redirect href={routes.profile} />;
  return <OtherUserProfile userId={userId} />;
}

function OtherUserProfile({ userId }: { userId: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const [tab, setTab] = useState<ProfileTab>('overview');
  const [menuOpen, setMenuOpen] = useState(false);
  const query = useQuery(UserProfileDocument, {
    variables: { userId },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const user = query.data?.user;
  const hidden = user?.isContentHidden ?? true;
  const journal = useUserCheckIns(userId, tab !== 'checkIns' || hidden);
  const { refetch } = query;
  const { refetch: refetchJournal } = journal;

  const refetchAll = useCallback(
    () => Promise.all([refetch(), tab === 'checkIns' && !hidden ? refetchJournal() : undefined]),
    [refetch, refetchJournal, tab, hidden],
  );
  const { refreshing, onRefresh } = useRefresh(refetchAll);
  // Follow state can change on another screen (a list, the requests): see it when this one returns.
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));

  const gone = !user && !!query.error && normalizeError(query.error).code === 'NOT_FOUND';

  if (user?.viewerRelationship === 'SELF') return <Redirect href={routes.profile} />;

  const name = user ? userName(user) : '';
  const rows = tab === 'checkIns' && !hidden ? journal.items : [];

  const header = (
    <Stack.Screen
      options={{
        title: user ? `@${user.username}` : t('nav.profile'),
        headerRight: !gone
          ? () => (
              <IconButton
                testID="user-more"
                icon="dots-horizontal"
                label={t('shell.moreActions')}
                onPress={() => setMenuOpen(true)}
              />
            )
          : undefined,
      }}
    />
  );

  if (gone) {
    return (
      <>
        {header}
        <Screen testID="screen-user" edges={['bottom']}>
          <EmptyState
            testID="user-gone"
            tone="neutral"
            icon="account-off-outline"
            title={t('social.profile.goneTitle')}
            body={t('social.profile.goneBody')}
            action={{
              label: t('social.profile.goneAction'),
              icon: 'arrow-left',
              onPress: () => (router.canGoBack() ? router.back() : router.replace(routes.home)),
            }}
          />
        </Screen>
      </>
    );
  }

  return (
    <>
      {header}
      <Screen testID="screen-user" edges={['bottom']} scroll={false}>
        <FlatList
          testID="user-list"
          data={rows}
          keyExtractor={(item) => item.id}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          onEndReached={() => void journal.loadMore()}
          onEndReachedThreshold={0.5}
          keyboardShouldPersistTaps="handled"
          contentContainerStyle={{ gap: spacing.md, paddingBottom: spacing.xl }}
          ListHeaderComponent={
            <DataState
              data={user}
              loading={query.loading}
              error={query.error}
              onRetry={() => void refetch().catch(() => undefined)}
              skeleton={<ProfileSkeleton />}
              testID="user-state"
            >
              {(person) => (
                <View style={{ gap: spacing.lg }}>
                  <ProfileHeader
                    user={person}
                    onOpenFollowers={
                      person.isContentHidden
                        ? undefined
                        : () => router.push(routes.followers(person.id))
                    }
                    onOpenFollowing={
                      person.isContentHidden
                        ? undefined
                        : () => router.push(routes.following(person.id))
                    }
                    actions={
                      <View style={{ gap: spacing.md }}>
                        {person.followsViewer ? (
                          <View style={{ flexDirection: 'row' }}>
                            <Tag
                              testID="user-follows-you"
                              tone="info"
                              icon="account-check-outline"
                              label={t('social.profile.followsYou')}
                            />
                          </View>
                        ) : null}
                        <FollowButton testID="user-follow" user={person} size="lg" fullWidth />
                        {person.hasRequestedViewer ? (
                          <Card testID="user-incoming-request" style={{ gap: spacing.md }}>
                            <Text variant="bodyStrong">
                              {t('social.profile.requestedYou', { name })}
                            </Text>
                            <RequestActions testID="user-request" user={person} />
                          </Card>
                        ) : null}
                      </View>
                    }
                  />
                  {person.isContentHidden ? (
                    <EmptyState
                      testID="user-private"
                      tone="accent"
                      icon="lock-outline"
                      title={t('social.profile.privateTitle')}
                      body={
                        person.viewerRelationship === 'REQUESTED'
                          ? t('social.profile.privateRequestedBody', { name })
                          : t('social.profile.privateBody', { name })
                      }
                    />
                  ) : (
                    <View>
                      <Tabs
                        items={[
                          { key: 'overview', label: t('shell.tabOverview') },
                          { key: 'checkIns', label: t('shell.tabCheckIns') },
                        ]}
                        value={tab}
                        onChange={setTab}
                      />
                      {tab === 'overview' ? (
                        <ProfileOverview user={person} userId={person.id} own={false} />
                      ) : (
                        <View testID="user-checkins" style={{ height: spacing.md }} />
                      )}
                    </View>
                  )}
                </View>
              )}
            </DataState>
          }
          renderItem={({ item }) => (
            <CheckInCard checkIn={item} testID={`journal-check-in-${item.id}`} />
          )}
          ListEmptyComponent={
            tab === 'checkIns' && user && !hidden ? (
              <JournalEmpty journal={journal} onRetry={() => void journal.refetch()} />
            ) : undefined
          }
          ListFooterComponent={tab === 'checkIns' ? <JournalFooter journal={journal} /> : undefined}
        />
      </Screen>
      <ActionSheet
        visible={menuOpen}
        onClose={() => setMenuOpen(false)}
        actions={[
          {
            key: 'report',
            label: t('shell.report'),
            icon: 'flag-outline',
            onPress: () => router.push(routes.report('USER', userId)),
          },
          {
            key: 'block',
            label: t('shell.block'),
            icon: 'cancel',
            destructive: true,
            onPress: () => router.push(routes.block(userId)),
          },
        ]}
      />
    </>
  );
}

import { router } from 'expo-router';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { ChallengesEntry } from '@/features/challenges/challenges-entry';
import { CheckInCard } from '@/features/checkin/check-in-card';
import { JournalEmpty, JournalFooter } from '@/features/checkin/journal-parts';
import { useUserCheckIns } from '@/features/checkin/use-user-check-ins';
import { DataState, useRefresh } from '@/features/system/data-state';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { routes } from '@/lib/routes';
import {
  Button,
  IconButton,
  Screen,
  ScreenHeader,
  Skeleton,
  SkeletonGroup,
  Tabs,
  ThemedRefreshControl,
  useTheme,
} from '@/ui';

import { ProfileHeader } from './profile-header';
import { ProfileOverview } from './profile-overview';
import { useOwnProfile } from './use-own-profile';

type ProfileTab = 'overview' | 'checkIns';

/** Placeholder shapes laid out like the header and the first Overview card. */
export function ProfileSkeleton() {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup
      testID="profile-skeleton"
      accessibilityLabel={t('ui.loading')}
      style={{ gap: spacing.lg }}
    >
      <Skeleton shape="block" />
      <Skeleton shape="circle" width={sizes.avatarXl} height={sizes.avatarXl} />
      <Skeleton width="60%" />
      <Skeleton width="35%" />
      <View style={{ flexDirection: 'row', gap: spacing.md }}>
        <Skeleton shape="block" style={{ flex: 1 }} height={sizes.buttonHeightLg} />
        <Skeleton shape="block" style={{ flex: 1 }} height={sizes.buttonHeightLg} />
      </View>
    </SkeletonGroup>
  );
}

/**
 * Own profile tab: header, Overview and Check-ins panels, settings and the entry lists. One list
 * holds everything: the header and the Overview are its header, and on the Check-ins tab the
 * journal (PRF-4) is its rows, so the cards are virtualized and paged by cursor.
 */
export function ProfileScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { account, loading, error, refetch } = useOwnProfile();
  const [tab, setTab] = useState<ProfileTab>('overview');
  const journal = useUserCheckIns(account?.id, tab !== 'checkIns');
  const { refetch: refetchJournal } = journal;

  const refetchAll = useCallback(
    () => Promise.all([refetch(), tab === 'checkIns' ? refetchJournal() : undefined]),
    [refetch, refetchJournal, tab],
  );
  const { refreshing, onRefresh } = useRefresh(refetchAll);
  // A check-in made, edited or deleted on another screen shows up when the tab is seen again.
  useRefetchOnRefocus(() => {
    if (tab === 'checkIns') void refetchJournal().catch(() => undefined);
  });

  const journalRows = tab === 'checkIns' ? journal.items : [];

  return (
    <Screen edges={['top']} scroll={false} testID="screen-profile">
      <FlatList
        testID="profile-list"
        data={journalRows}
        keyExtractor={(item) => item.id}
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
        onEndReached={() => void journal.loadMore()}
        onEndReachedThreshold={0.5}
        keyboardShouldPersistTaps="handled"
        contentContainerStyle={{ gap: spacing.md, paddingBottom: spacing.xl }}
        ListHeaderComponent={
          <View>
            <ScreenHeader
              title={t('nav.profile')}
              trailing={
                <IconButton
                  testID="profile-settings"
                  icon="cog-outline"
                  label={t('shell.settings')}
                  onPress={() => router.push(routes.settings)}
                />
              }
            />
            <DataState
              data={account}
              loading={loading}
              error={error}
              onRetry={() => void refetch().catch(() => undefined)}
              skeleton={<ProfileSkeleton />}
              testID="profile-state"
            >
              {(me) => (
                <View style={{ gap: spacing.lg }}>
                  <ProfileHeader
                    user={me.profile}
                    onOpenFollowers={() => router.push(routes.followers(me.id))}
                    onOpenFollowing={() => router.push(routes.following(me.id))}
                    actions={
                      <Button
                        testID="profile-edit"
                        label={t('shell.editProfile')}
                        icon="account-edit-outline"
                        variant="secondary"
                        fullWidth
                        onPress={() => router.push(routes.editProfile)}
                      />
                    }
                  />
                </View>
              )}
            </DataState>
            <Tabs
              style={{ marginTop: spacing.lg }}
              items={[
                { key: 'overview', label: t('shell.tabOverview') },
                { key: 'checkIns', label: t('shell.tabCheckIns') },
              ]}
              value={tab}
              onChange={setTab}
            />
            {tab === 'overview' ? (
              <View style={{ gap: spacing.lg }}>
                {account ? <ProfileOverview user={account.profile} userId={account.id} /> : null}
                <View style={{ paddingTop: account ? 0 : spacing.lg }}>
                  <ChallengesEntry />
                </View>
              </View>
            ) : (
              <View testID="profile-checkins" style={{ height: spacing.md }} />
            )}
          </View>
        }
        renderItem={({ item }) => (
          <CheckInCard checkIn={item} testID={`journal-check-in-${item.id}`} />
        )}
        ListEmptyComponent={
          tab === 'checkIns' ? (
            <JournalEmpty
              // Without a profile there is no journal to ask for: the profile's own error and retry apply.
              journal={account ? journal : { ...journal, error: error ?? null }}
              own
              onRetry={() => void (account ? journal.refetch() : refetch()).catch(() => undefined)}
            />
          ) : undefined
        }
        ListFooterComponent={tab === 'checkIns' ? <JournalFooter journal={journal} /> : undefined}
      />
    </Screen>
  );
}

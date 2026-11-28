import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { ChallengesEntry } from '@/features/challenges/challenges-entry';
import { DataState, useRefresh } from '@/features/system/data-state';
import { routes } from '@/lib/routes';
import {
  EmptyState,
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
import { useOwnProfile, type OwnProfile } from './use-own-profile';

type ProfileTab = 'overview' | 'checkIns';

/** Placeholder shapes laid out like the header and the first Overview card. */
function ProfileSkeleton() {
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
 * Check-ins tab (PRF-4). The journal list arrives with the check-in feature (Phase 3); until
 * then the tab says what will be here, using the check-in count the server already provides.
 */
function CheckInsPanel({ user }: { user: OwnProfile }) {
  const { t } = useTranslation();
  return (
    <View testID="profile-checkins" style={{ paddingTop: 0 }}>
      {user.checkInsCount > 0 ? (
        <EmptyState
          icon="map-marker-check-outline"
          title={t('profile.checkIns.countTitle', { count: user.checkInsCount })}
          body={t('profile.checkIns.countBody')}
        />
      ) : (
        <EmptyState
          icon="map-marker-check-outline"
          title={t('profile.checkIns.emptyTitle')}
          body={t('profile.checkIns.emptyBody')}
          action={{
            label: t('shell.discoverPlaces'),
            icon: 'compass-outline',
            onPress: () => router.push(routes.explore),
          }}
        />
      )}
    </View>
  );
}

/** Own profile tab: header, Overview and Check-ins panels, settings and the entry lists. */
export function ProfileScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { account, loading, error, refetch } = useOwnProfile();
  const { refreshing, onRefresh } = useRefresh(refetch);
  const [tab, setTab] = useState<ProfileTab>('overview');

  return (
    <Screen
      edges={['top']}
      testID="screen-profile"
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
    >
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
            <ProfileHeader user={me.profile} onEdit={() => router.push(routes.editProfile)} />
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
      ) : account ? (
        <CheckInsPanel user={account.profile} />
      ) : (
        <EmptyState
          icon="map-marker-check-outline"
          title={t('profile.checkIns.emptyTitle')}
          body={t('profile.checkIns.emptyBody')}
        />
      )}
    </Screen>
  );
}

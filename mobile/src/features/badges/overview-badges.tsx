import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { SectionEmpty } from '@/features/profile/overview-section';
import { useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Notice, ProgressBar, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import { BadgeTile } from './badge-tile';
import type { useBadgeCollection } from './use-badge-collection';

export type OverviewBadgeState = ReturnType<typeof useBadgeCollection>;

/** Earned badges shown in the Overview preview row; the rest are one tap away in the collection. */
const previewCount = 4;

function BadgeSkeleton({ testID }: { testID: string }) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} style={{ flexDirection: 'row', gap: spacing.md }}>
      {[0, 1, 2, 3].map((index) => (
        <View key={index} style={{ flex: 1, alignItems: 'center', gap: spacing.xs }}>
          <Skeleton shape="circle" width={sizes.avatarLg} height={sizes.avatarLg} />
          <Skeleton width="70%" />
        </View>
      ))}
    </SkeletonGroup>
  );
}

/**
 * Body of the Overview "Badges" section (PRF-3): the earned badges as a row of tiles that open
 * their detail, the designed empty line, or the private line when the server says the content is
 * hidden. Own badges open without a user id; another user's carry theirs.
 */
export function BadgesPreview({
  state,
  own,
  userId,
}: {
  state: OverviewBadgeState;
  own: boolean;
  userId: string;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const errorMessage = useErrorMessage();
  const { collection } = state;

  if (!collection) {
    if (state.error) {
      return (
        <Notice
          testID="profile-badges-error"
          tone="danger"
          title={t('badges.loadErrorTitle')}
          body={errorMessage(state.error)}
          actions={[
            {
              label: t('ui.retry'),
              variant: 'primary',
              loading: state.loading,
              onPress: () => void state.refetch().catch(() => undefined),
            },
          ]}
        />
      );
    }
    return <BadgeSkeleton testID="profile-badges-skeleton" />;
  }
  if (collection.isContentHidden) {
    return <SectionEmpty testID="profile-badges-private" text={t('badges.privateOverview')} />;
  }
  const earned = collection.badges.filter((item) => item.isEarned).slice(0, previewCount);
  if (earned.length === 0) {
    return (
      <SectionEmpty
        testID="profile-badges-empty"
        text={own ? t('profile.overview.badgesEmpty') : t('profile.overview.badgesEmptyOther')}
      />
    );
  }
  return (
    <View testID="profile-badges-preview" style={{ flexDirection: 'row', gap: spacing.xs }}>
      {earned.map((item) => (
        <View key={item.badge.id} style={{ flex: 1 }}>
          <BadgeTile
            testID={`profile-badge-${item.badge.id}`}
            item={item}
            onPress={() => router.push(routes.badge(item.badge.id, own ? {} : { userId }))}
          />
        </View>
      ))}
      {Array.from({ length: previewCount - earned.length }, (_, index) => (
        <View key={`pad-${index}`} style={{ flex: 1 }} />
      ))}
    </View>
  );
}

/** Body of the "Badge progress" section: the "x of 50" line and its bar, from the server numbers. */
export function BadgeProgressSummary({ state }: { state: OverviewBadgeState }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const { collection } = state;
  if (!collection) {
    return state.error ? null : (
      <SkeletonGroup testID="profile-progress-skeleton" style={{ gap: spacing.sm }}>
        <Skeleton width="50%" />
        <Skeleton shape="block" height={spacing.sm} />
      </SkeletonGroup>
    );
  }
  const numbers = {
    earned: format.number(collection.earnedCount),
    total: format.number(collection.totalCount),
  };
  return (
    <View style={{ gap: spacing.sm }}>
      <Text variant="bodyStrong" testID="profile-progress-text">
        {t('profile.overview.progressLine', numbers)}
      </Text>
      <ProgressBar
        testID="profile-progress"
        tone="accent"
        value={collection.earnedCount}
        max={collection.totalCount}
        accessibilityLabel={t('profile.overview.progressLine', numbers)}
      />
    </View>
  );
}

/** Body of the "Special achievements" section: the monthly winner badges, outside the collection. */
export function AchievementsList({
  state,
  own,
  userId,
}: {
  state: OverviewBadgeState;
  own: boolean;
  userId: string;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { collection } = state;
  if (!collection) {
    return state.error ? null : <BadgeSkeleton testID="profile-achievements-skeleton" />;
  }
  if (collection.monthlyBadges.length === 0) {
    return own ? (
      <SectionEmpty
        testID="profile-achievements-empty"
        text={t('profile.overview.achievementsEmpty')}
      />
    ) : null;
  }
  return (
    <View testID="profile-achievements-list" style={{ flexDirection: 'row', flexWrap: 'wrap' }}>
      {collection.monthlyBadges.map((item) => (
        <View
          key={`${item.badge.id}-${item.month}`}
          style={{ width: '25%', paddingHorizontal: spacing.xxs }}
        >
          <BadgeTile
            testID={`profile-monthly-${item.badge.id}-${item.month}`}
            item={item}
            onPress={() =>
              router.push(
                routes.badge(item.badge.id, {
                  userId: own ? undefined : userId,
                  month: item.month ?? undefined,
                }),
              )
            }
          />
        </View>
      ))}
    </View>
  );
}

/** Whether the achievements section belongs on the profile: always on the own one, otherwise only with some. */
export function hasAchievements(state: OverviewBadgeState, own: boolean): boolean {
  if (!state.collection && state.error) return false;
  if (own) return true;
  return (state.collection?.monthlyBadges.length ?? 0) > 0;
}

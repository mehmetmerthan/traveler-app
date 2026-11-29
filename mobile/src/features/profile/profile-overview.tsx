import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import {
  AchievementsList,
  BadgeProgressSummary,
  BadgesPreview,
  hasAchievements,
} from '@/features/badges/overview-badges';
import { useBadgeCollection } from '@/features/badges/use-badge-collection';
import { VisitMapPreview } from '@/features/map/visit-map-preview';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { useIncomingRequestCount } from '@/features/social/use-follow-requests';
import { OverviewStatistics } from '@/features/statistics/overview-statistics';
import { routes } from '@/lib/routes';
import {
  BadgeArt,
  Card,
  CounterBadge,
  Divider,
  Icon,
  ListItem,
  Text,
  useTheme,
  type IconName,
} from '@/ui';

import { OverviewSection, SectionEmpty } from './overview-section';

/** What the Overview shows of a profile: the own `ProfileFields` or another user's. */
export type OverviewUser = {
  hometown?: { name: string; artworkKey?: string } | null;
};

/** The entries to the follower lists and the requests, only on the own profile. */
function ConnectionEntries({ userId }: { userId: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { count, refetch } = useIncomingRequestCount();
  // Requests answered on their own screen change the number: ask again when this tab is seen.
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  const entries: {
    key: string;
    icon: IconName;
    label: string;
    subtitle?: string;
    badge?: number;
    onPress: () => void;
  }[] = [
    {
      key: 'followers',
      icon: 'account-multiple-outline',
      label: t('shell.followers'),
      onPress: () => router.push(routes.followers(userId)),
    },
    {
      key: 'following',
      icon: 'account-arrow-right-outline',
      label: t('shell.following'),
      onPress: () => router.push(routes.following(userId)),
    },
    {
      key: 'requests',
      icon: 'account-clock-outline',
      label: t('shell.followRequests'),
      subtitle: count > 0 ? t('social.requests.waiting', { count }) : undefined,
      badge: count,
      onPress: () => router.push(routes.followRequests),
    },
  ];
  return (
    <Card>
      {entries.map((entry, index) => (
        <View key={entry.key}>
          {index > 0 ? <Divider inset="xxxl" /> : null}
          <ListItem
            testID={`profile-entry-${entry.key}`}
            icon={entry.icon}
            title={entry.label}
            subtitle={entry.subtitle}
            trailing={
              entry.badge ? (
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
                  <CounterBadge
                    testID="profile-requests-badge"
                    count={entry.badge}
                    accessibilityLabel={t('social.requests.waiting', { count: entry.badge })}
                  />
                  <Icon name="chevron-right" color="textSecondary" />
                </View>
              ) : undefined
            }
            onPress={entry.onPress}
          />
        </View>
      ))}
    </Card>
  );
}

/**
 * Overview tab (PRF-3, OPR-2). Every section is real: the earned badges, the overall badge
 * progress, the hometown plate, the visit map preview, the headline statistics and the monthly
 * winner badges (special achievements). What a viewer may see is the server's decision: hidden
 * badges and statistics arrive as `isContentHidden` and null and show a quiet private line; the
 * client compares nothing. On the own profile the sections lead to their editors and the follow
 * lists and requests are listed; on another user's profile everything is read-only, the hometown
 * section appears only when one is set, the achievements only when there are some, and the
 * owner-only entries are left out (D-067).
 */
export function ProfileOverview({
  user,
  userId,
  own = true,
}: {
  user: OverviewUser;
  userId: string;
  own?: boolean;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const badges = useBadgeCollection(userId);
  const { refetch: refetchBadges } = badges;
  // A badge earned since the last visit: ask again when this tab is seen.
  useRefetchOnRefocus(() => void refetchBadges().catch(() => undefined));
  const openCollection = () => router.push(own ? routes.badges : routes.userBadges(userId));

  return (
    <View testID="profile-overview" style={{ gap: spacing.lg, paddingTop: spacing.lg }}>
      <OverviewSection
        testID="profile-entry-badges"
        icon="medal-outline"
        title={t('profile.overview.badges')}
        actionLabel={t('profile.overview.open')}
        onAction={openCollection}
      >
        <BadgesPreview state={badges} own={own} userId={userId} />
      </OverviewSection>

      <OverviewSection
        testID="profile-entry-progress"
        icon="progress-star"
        title={t('profile.overview.progress')}
      >
        <BadgeProgressSummary state={badges} />
      </OverviewSection>

      {own || user.hometown ? (
        <OverviewSection
          testID="profile-entry-hometown"
          icon="home-city-outline"
          title={t('shell.hometown')}
          actionLabel={
            own
              ? user.hometown
                ? t('profile.overview.change')
                : t('profile.overview.choose')
              : undefined
          }
          onAction={own ? () => router.push(routes.hometown) : undefined}
        >
          {user.hometown ? (
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
              {user.hometown.artworkKey ? (
                <BadgeArt
                  testID="profile-hometown-art"
                  artworkKey={user.hometown.artworkKey}
                  group="ACHIEVEMENT"
                  size="md"
                  name={t('badgeArt.hometown', { province: user.hometown.name })}
                />
              ) : null}
              <Text variant="body" style={{ flex: 1 }}>
                {t('profile.hometownChip', { province: user.hometown.name })}
              </Text>
            </View>
          ) : (
            <Text variant="body" color="textSecondary">
              {t('profile.overview.hometownEmpty')}
            </Text>
          )}
        </OverviewSection>
      ) : null}

      <OverviewSection
        testID="profile-entry-map"
        icon="map-outline"
        title={t('shell.visitMap')}
        actionLabel={t('profile.overview.open')}
        onAction={() => router.push(routes.visitMap(userId))}
      >
        <VisitMapPreview
          userId={userId}
          empty={
            <SectionEmpty
              testID="profile-map-empty"
              text={own ? t('profile.overview.mapEmpty') : t('profile.overview.mapEmptyOther')}
            />
          }
        />
      </OverviewSection>

      <OverviewSection
        testID="profile-entry-stats"
        icon="chart-line"
        title={t('shell.statistics')}
        actionLabel={t('profile.overview.open')}
        onAction={() => router.push(routes.statistics(userId))}
      >
        <OverviewStatistics userId={userId} />
      </OverviewSection>

      {hasAchievements(badges, own) ? (
        <OverviewSection
          testID="profile-achievements"
          icon="star-circle-outline"
          title={t('profile.overview.achievements')}
        >
          <AchievementsList state={badges} own={own} userId={userId} />
        </OverviewSection>
      ) : null}

      {own ? <ConnectionEntries userId={userId} /> : null}
    </View>
  );
}

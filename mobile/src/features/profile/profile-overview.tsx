import { router } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { VisitMapPreview } from '@/features/map/visit-map-preview';
import { routes } from '@/lib/routes';
import {
  Button,
  Card,
  Divider,
  Icon,
  ListItem,
  StatTile,
  Text,
  useTheme,
  type IconName,
} from '@/ui';

import type { OwnProfile } from './use-own-profile';

/** One section of the Overview: a title, an optional action, and a body or a designed empty state. */
function Section({
  testID,
  icon,
  title,
  actionLabel,
  onAction,
  children,
}: {
  testID: string;
  icon: IconName;
  title: string;
  actionLabel?: string;
  onAction?: () => void;
  children: ReactNode;
}) {
  const { spacing } = useTheme();
  return (
    <Card testID={testID} style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
        <Icon name={icon} size="md" color="primary" />
        <Text variant="title3" accessibilityRole="header" style={{ flex: 1 }}>
          {title}
        </Text>
        {actionLabel && onAction ? (
          <Button
            testID={`${testID}-action`}
            label={actionLabel}
            variant="ghost"
            size="sm"
            onPress={onAction}
          />
        ) : null}
      </View>
      {children}
    </Card>
  );
}

/** The quiet empty state inside a section: says what will appear and why it is not there yet. */
function SectionEmpty({ testID, text }: { testID: string; text: string }) {
  const { colors, spacing, radii } = useTheme();
  return (
    <View
      testID={testID}
      style={{
        padding: spacing.lg,
        borderRadius: radii.sm,
        backgroundColor: colors.sunken,
      }}
    >
      <Text variant="body" color="textSecondary">
        {text}
      </Text>
    </View>
  );
}

/**
 * Overview tab (PRF-3). Counts that the server already sends are real; the badge collection,
 * progress and achievements arrive in Phase 5 and show designed empty states until then. The
 * visit map (P3-08) is real: a static preview of the visited places that opens the map screen.
 */
export function ProfileOverview({ user, userId }: { user: OwnProfile; userId: string }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const connections: { key: string; icon: IconName; label: string; onPress: () => void }[] = [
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
      onPress: () => router.push(routes.followRequests),
    },
  ];

  return (
    <View testID="profile-overview" style={{ gap: spacing.lg, paddingTop: spacing.lg }}>
      <Section
        testID="profile-entry-badges"
        icon="medal-outline"
        title={t('profile.overview.badges')}
        actionLabel={t('profile.overview.open')}
        onAction={() => router.push(routes.badges)}
      >
        {user.earnedBadgesCount > 0 ? (
          <Text variant="body">
            {t('profile.overview.badgesEarned', { count: user.earnedBadgesCount })}
          </Text>
        ) : (
          <SectionEmpty testID="profile-badges-empty" text={t('profile.overview.badgesEmpty')} />
        )}
        <SectionEmpty testID="profile-progress-empty" text={t('profile.overview.progressEmpty')} />
      </Section>

      <Section
        testID="profile-entry-hometown"
        icon="home-city-outline"
        title={t('shell.hometown')}
        actionLabel={user.hometown ? t('profile.overview.change') : t('profile.overview.choose')}
        onAction={() => router.push(routes.hometown)}
      >
        <Text variant="body" color={user.hometown ? 'textPrimary' : 'textSecondary'}>
          {user.hometown
            ? t('profile.hometownChip', { province: user.hometown.name })
            : t('profile.overview.hometownEmpty')}
        </Text>
      </Section>

      <Section
        testID="profile-entry-map"
        icon="map-outline"
        title={t('shell.visitMap')}
        actionLabel={t('profile.overview.open')}
        onAction={() => router.push(routes.visitMap(userId))}
      >
        <VisitMapPreview
          userId={userId}
          empty={<SectionEmpty testID="profile-map-empty" text={t('profile.overview.mapEmpty')} />}
        />
      </Section>

      <Section
        testID="profile-entry-stats"
        icon="chart-line"
        title={t('shell.statistics')}
        actionLabel={t('profile.overview.open')}
        onAction={() => router.push(routes.statistics(userId))}
      >
        <View style={{ flexDirection: 'row', gap: spacing.md }}>
          <StatTile
            style={{ flex: 1 }}
            value={user.checkInsCount}
            label={t('profile.stats.checkIns')}
          />
          <StatTile
            style={{ flex: 1 }}
            value={user.earnedBadgesCount}
            label={t('profile.stats.badges')}
          />
        </View>
      </Section>

      <Section
        testID="profile-achievements"
        icon="star-circle-outline"
        title={t('profile.overview.achievements')}
      >
        <SectionEmpty
          testID="profile-achievements-empty"
          text={t('profile.overview.achievementsEmpty')}
        />
      </Section>

      <Card>
        {connections.map((entry, index) => (
          <View key={entry.key}>
            {index > 0 ? <Divider inset="xxxl" /> : null}
            <ListItem
              testID={`profile-entry-${entry.key}`}
              icon={entry.icon}
              title={entry.label}
              onPress={entry.onPress}
            />
          </View>
        ))}
      </Card>
    </View>
  );
}

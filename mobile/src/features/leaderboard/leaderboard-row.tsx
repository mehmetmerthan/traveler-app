import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { monthLabel } from '@/features/badges/badge-presentation';
import { ProfileAvatar } from '@/features/profile/profile-images';
import { useOpenProfile } from '@/features/social/use-open-profile';
import { userName } from '@/features/social/user-row';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  BadgeArt,
  Card,
  Icon,
  RankMedal,
  Skeleton,
  SkeletonGroup,
  Tag,
  Text,
  Touchable,
  useTheme,
} from '@/ui';

import type { LeaderboardEntryData, LeaderboardViewerData } from './use-leaderboard';

type SpecialBadgeData = LeaderboardEntryData['specialBadge'];

/** True for the viewer's own entry; the server marks it through the relationship, not the app. */
export function isOwnEntry(entry: LeaderboardEntryData): boolean {
  return entry.user.viewerRelationship === 'SELF';
}

/**
 * The special achievement badge of a row (BR-10.9, LDB-4): the user's most recent monthly winner
 * medal as the server sends it, opening its detail for that month. Nothing is drawn without one.
 */
export function SpecialBadge({
  badge,
  userId,
  testID,
}: {
  badge: SpecialBadgeData;
  /** Whose badge it is; omitted for the viewer's own. */
  userId?: string;
  testID?: string;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  if (!badge) return null;
  const month = monthLabel(badge.month, format.lang);
  const name = badge.badge.name;
  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={t('leaderboard.specialBadge', { name, month: month ?? '' })}
      onPress={() =>
        router.push(routes.badge(badge.badge.id, { userId, month: badge.month ?? undefined }))
      }
    >
      <BadgeArt
        artworkKey={badge.badge.artworkKey}
        group={badge.badge.group}
        tier={badge.badge.tier}
        state="earned"
        size="sm"
        monthLabel={month}
        decorative
      />
    </Touchable>
  );
}

/** One ranked person below the podium: rank, avatar, name, `@username`, points, special badge. */
export function LeaderboardRow({ entry, testID }: { entry: LeaderboardEntryData; testID: string }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing } = useTheme();
  const openProfile = useOpenProfile();
  const own = isOwnEntry(entry);
  const name = userName(entry.user);
  const points = format.points(entry.points);
  return (
    <Card
      testID={testID}
      padding="md"
      style={own ? { backgroundColor: colors.primarySoft } : undefined}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
        <Touchable
          testID={`${testID}-open`}
          accessibilityRole="button"
          accessibilityLabel={t('leaderboard.rowLabel', {
            rank: entry.rank,
            name,
            username: entry.user.username,
            points,
          })}
          onPress={() => openProfile(entry.user.id)}
          style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: spacing.md }}
        >
          <RankMedal rank={entry.rank} size="sm" />
          <ProfileAvatar photo={entry.user.avatar} name={name} size="md" decorative />
          <View style={{ flex: 1, gap: spacing.xxs }}>
            <Text variant="bodyStrong" numberOfLines={1}>
              {name}
            </Text>
            <Text variant="caption" color="textSecondary" numberOfLines={1}>
              {`@${entry.user.username}`}
            </Text>
          </View>
          <View style={{ alignItems: 'flex-end' }}>
            <Text variant="numeralSmall" testID={`${testID}-points`}>
              {points}
            </Text>
            <Text variant="caption" color="textSecondary">
              {t('leaderboard.pointsUnit')}
            </Text>
          </View>
        </Touchable>
        <SpecialBadge
          testID={`${testID}-badge`}
          badge={entry.specialBadge}
          userId={own ? undefined : entry.user.id}
        />
      </View>
    </Card>
  );
}

/** One of ranks 1 to 3 on the podium. The first place stands taller and larger than the others. */
function PodiumPlace({ entry }: { entry: LeaderboardEntryData }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const openProfile = useOpenProfile();
  const first = entry.rank === 1;
  const name = userName(entry.user);
  const points = format.points(entry.points);
  return (
    <View
      style={{ flex: 1, paddingTop: first ? 0 : spacing.lg }}
      testID={`leaderboard-podium-${entry.rank}`}
    >
      <Touchable
        testID={`leaderboard-podium-${entry.rank}-open`}
        accessibilityRole="button"
        accessibilityLabel={t('leaderboard.rowLabel', {
          rank: entry.rank,
          name,
          username: entry.user.username,
          points,
        })}
        onPress={() => openProfile(entry.user.id)}
        style={{ alignItems: 'center', gap: spacing.xs }}
      >
        <RankMedal rank={entry.rank} size={first ? 'lg' : 'md'} />
        <ProfileAvatar
          photo={entry.user.avatar}
          name={name}
          size={first ? 'lg' : 'md'}
          decorative
        />
        <Text variant="bodyStrong" numberOfLines={1} style={{ textAlign: 'center' }}>
          {entry.user.firstName}
        </Text>
        <Text variant="caption" color="textSecondary" numberOfLines={1}>
          {`@${entry.user.username}`}
        </Text>
        <Text variant="numeralSmall" testID={`leaderboard-podium-${entry.rank}-points`}>
          {points}
        </Text>
      </Touchable>
      <View style={{ alignItems: 'center', paddingTop: spacing.xs }}>
        <SpecialBadge
          testID={`leaderboard-podium-${entry.rank}-badge`}
          badge={entry.specialBadge}
          userId={isOwnEntry(entry) ? undefined : entry.user.id}
        />
      </View>
    </View>
  );
}

/**
 * The top three as a podium (LDB-5): first place in the middle and highest, second on its left,
 * third on its right. Which entries stand here is decided by the rank the server sent, never by
 * counting rows.
 */
export function Podium({ entries }: { entries: readonly LeaderboardEntryData[] }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const place = (rank: number) => entries.find((entry) => entry.rank === rank);
  const arranged = [place(2), place(1), place(3)];
  if (arranged.every((entry) => entry === undefined)) return null;
  return (
    <Card testID="leaderboard-podium" padding="md" accessibilityLabel={t('leaderboard.podium')}>
      <View style={{ flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm }}>
        {arranged.map((entry, index) =>
          entry ? (
            <PodiumPlace key={entry.user.id} entry={entry} />
          ) : (
            <View key={`gap-${index}`} style={{ flex: 1 }} />
          ),
        )}
      </View>
    </Card>
  );
}

/**
 * The viewer's own place when their row is not on the loaded pages, pinned under the list
 * (BR-10.6, LDB-6). Ranked: rank, points and the special badge from `viewer`. Unranked: a clear
 * "not ranked yet" line that says how to get on the board. The numbers are the server's.
 */
export function ViewerRow({
  viewer,
  period,
}: {
  viewer: LeaderboardViewerData;
  period: 'THIS_MONTH' | 'ALL_TIME';
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { colors, spacing } = useTheme();
  const points = format.points(viewer.points);
  const rank = viewer.isRanked ? viewer.rank : null;
  return (
    <Card
      testID="leaderboard-viewer"
      padding="md"
      style={{ backgroundColor: colors.primarySoft }}
      accessibilityLabel={
        rank !== null
          ? t('leaderboard.viewerLabel', { rank, points })
          : t('leaderboard.unrankedLabel')
      }
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        {rank !== null ? (
          <RankMedal rank={rank} size="sm" />
        ) : (
          <Icon name="flag-outline" color="onPrimarySoft" />
        )}
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.xs }}>
            <Text variant="bodyStrong" numberOfLines={1}>
              {rank !== null ? t('leaderboard.you') : t('leaderboard.unrankedTitle')}
            </Text>
            {rank !== null ? <Tag label={t('leaderboard.yourRank')} tone="primary" /> : null}
          </View>
          {rank === null ? (
            <Text variant="caption" color="textSecondary" testID="leaderboard-viewer-hint">
              {t(`leaderboard.unrankedHint.${period}`)}
            </Text>
          ) : null}
        </View>
        {rank !== null ? (
          <View style={{ alignItems: 'flex-end' }}>
            <Text variant="numeralSmall" testID="leaderboard-viewer-points">
              {points}
            </Text>
            <Text variant="caption" color="textSecondary">
              {t('leaderboard.pointsUnit')}
            </Text>
          </View>
        ) : null}
        <SpecialBadge testID="leaderboard-viewer-badge" badge={viewer.specialBadge} />
      </View>
    </Card>
  );
}

/** Placeholder podium and rows while the first page loads. */
export function LeaderboardSkeleton({
  label,
  testID,
  podium = true,
}: {
  label: string;
  testID?: string;
  /** False for the next page, which has rows only. */
  podium?: boolean;
}) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.md }}>
      {podium ? (
        <Card padding="md">
          <View style={{ flexDirection: 'row', gap: spacing.sm, alignItems: 'flex-end' }}>
            {[sizes.avatarMd, sizes.avatarLg, sizes.avatarMd].map((size, index) => (
              <View key={index} style={{ flex: 1, alignItems: 'center', gap: spacing.sm }}>
                <Skeleton shape="circle" width={size} height={size} />
                <Skeleton shape="line" width="60%" />
                <Skeleton shape="line" width="40%" />
              </View>
            ))}
          </View>
        </Card>
      ) : null}
      {[0, 1, 2, 3].map((row) => (
        <Card key={row} padding="md">
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
            <Skeleton shape="circle" width={sizes.avatarSm} height={sizes.avatarSm} />
            <Skeleton shape="circle" width={sizes.avatarMd} height={sizes.avatarMd} />
            <View style={{ flex: 1, gap: spacing.sm }}>
              <Skeleton shape="line" width="45%" />
              <Skeleton shape="line" width="30%" />
            </View>
          </View>
        </Card>
      ))}
    </SkeletonGroup>
  );
}

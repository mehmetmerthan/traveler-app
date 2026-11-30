import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Linking, View } from 'react-native';

import { BadgeArt, Chip, StatTile, Tag, Text, useTheme } from '@/ui';

import { ProfileAvatar, ProfileCover } from './profile-images';
import { socialPlatformIcons, type SocialPlatformCode } from './social-links';

/** The fields of the own profile the header shows (a subset of `ProfileFields`). */
export type ProfileHeaderUser = {
  firstName: string;
  lastName: string;
  username: string;
  bio?: string | null;
  avatar?: { url: string } | null;
  cover?: { url: string } | null;
  hometown?: { code: string; name: string; artworkKey?: string } | null;
  followersCount: number;
  followingCount: number;
  uniquePlacesCount: number;
  totalPoints: number;
  socialLinks: readonly { platform: string; url: string }[];
};

/**
 * Header of a profile (PRF-1, OPR-1): cover, avatar that overlaps its lower edge, name, username,
 * bio, hometown chip, social links, the four counters and a slot for the actions under them (Edit
 * profile on the own profile, the follow controls on another one). The follower and following
 * tiles open their lists when a handler is given. The hometown shows its province plate (the
 * hometown badge, BR-8: a profile attribute, no points) next to the text chip.
 */
export function ProfileHeader({
  user,
  actions,
  onOpenFollowers,
  onOpenFollowing,
}: {
  user: ProfileHeaderUser;
  actions?: ReactNode;
  onOpenFollowers?: () => void;
  onOpenFollowing?: () => void;
}) {
  const { t } = useTranslation();
  const { spacing, sizes, radii } = useTheme();
  const fullName = `${user.firstName} ${user.lastName}`.trim();

  return (
    <View testID="profile-header" style={{ gap: spacing.lg }}>
      <View>
        <ProfileCover
          testID="profile-cover"
          photo={user.cover}
          decorative
          style={{ borderRadius: radii.none }}
        />
        <View style={{ marginTop: -(sizes.avatarXl / 2), paddingHorizontal: spacing.lg }}>
          <ProfileAvatar
            testID="profile-avatar"
            photo={user.avatar}
            name={fullName}
            size="xl"
            ring
          />
        </View>
      </View>

      <View style={{ gap: spacing.xs }}>
        <Text variant="title1" accessibilityRole="header" testID="profile-name">
          {fullName}
        </Text>
        <Text variant="body" color="textSecondary" testID="profile-username">
          {`@${user.username}`}
        </Text>
        {user.bio ? (
          <Text variant="body" selectable testID="profile-bio" style={{ paddingTop: spacing.xs }}>
            {user.bio}
          </Text>
        ) : null}
      </View>

      {user.hometown || user.socialLinks.length > 0 ? (
        <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm }}>
          {user.hometown ? (
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
              {user.hometown.artworkKey ? (
                <BadgeArt
                  testID="profile-hometown-badge"
                  artworkKey={user.hometown.artworkKey}
                  group="ACHIEVEMENT"
                  size="sm"
                  name={t('badgeArt.hometown', { province: user.hometown.name })}
                />
              ) : null}
              <Tag
                testID="profile-hometown"
                tone="accent"
                icon="home-city-outline"
                label={t('profile.hometownChip', { province: user.hometown.name })}
              />
            </View>
          ) : null}
          {user.socialLinks.map((link) => (
            <Chip
              key={link.platform}
              testID={`profile-link-${link.platform}`}
              label={t(`profile.platforms.${link.platform}`, { defaultValue: link.platform })}
              icon={socialPlatformIcons[link.platform as SocialPlatformCode] ?? 'link-variant'}
              onPress={() => void Linking.openURL(link.url).catch(() => undefined)}
            />
          ))}
        </View>
      ) : null}

      <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.md }}>
        <StatTile
          testID="stat-followers"
          style={{ flexGrow: 1, flexBasis: '45%' }}
          value={user.followersCount}
          label={t('profile.stats.followers')}
          onPress={onOpenFollowers}
          accessibilityHint={onOpenFollowers ? t('profile.stats.openList') : undefined}
        />
        <StatTile
          testID="stat-following"
          style={{ flexGrow: 1, flexBasis: '45%' }}
          value={user.followingCount}
          label={t('profile.stats.following')}
          onPress={onOpenFollowing}
          accessibilityHint={onOpenFollowing ? t('profile.stats.openList') : undefined}
        />
        <StatTile
          testID="stat-places"
          style={{ flexGrow: 1, flexBasis: '45%' }}
          value={user.uniquePlacesCount}
          label={t('profile.stats.places')}
        />
        <StatTile
          testID="stat-points"
          style={{ flexGrow: 1, flexBasis: '45%' }}
          value={user.totalPoints}
          label={t('profile.stats.points')}
        />
      </View>

      {actions}
    </View>
  );
}

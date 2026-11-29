import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import type { UserRowFieldsFragment } from '@/graphql/graphql';
import { ProfileAvatar } from '@/features/profile/profile-images';
import { Card, Icon, Skeleton, SkeletonGroup, Text, Touchable, useTheme } from '@/ui';

/** A person as lists show them (the `UserRowFields` fragment). */
export type UserRowData = UserRowFieldsFragment;

/** What the row draws; a blocked user (basic identity) fits it as well as a full person. */
export type UserRowIdentity = Pick<UserRowData, 'username' | 'firstName' | 'lastName' | 'avatar'>;

export type UserRowProps = {
  user: UserRowIdentity;
  /** Opens the profile. Without it the row is plain content (a blocked user has no profile to open). */
  onPress?: () => void;
  /** Replaces the forward chevron (a follow button, a remove action). */
  trailing?: ReactNode;
  /** Full-width content under the row (the accept and reject buttons of a request). */
  footer?: ReactNode;
  testID?: string;
};

/** The full name as lists show it. */
export function userName(user: Pick<UserRowData, 'firstName' | 'lastName'>): string {
  return `${user.firstName} ${user.lastName}`.trim();
}

/** A person as a card row: avatar, full name, `@username`, and a way into their profile. */
export function UserRow({ user, onPress, trailing, footer, testID }: UserRowProps) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const name = userName(user);
  return (
    <Card testID={testID} padding="md" style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        {onPress ? (
          <Touchable
            testID={testID ? `${testID}-open` : undefined}
            accessibilityRole="button"
            accessibilityLabel={t('social.user.openLabel', { name, username: user.username })}
            onPress={onPress}
            style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: spacing.md }}
          >
            <ProfileAvatar photo={user.avatar} name={name} size="md" decorative />
            <View style={{ flex: 1, gap: spacing.xxs }}>
              <Text variant="bodyStrong" numberOfLines={1}>
                {name}
              </Text>
              <Text variant="caption" color="textSecondary" numberOfLines={1}>
                {`@${user.username}`}
              </Text>
            </View>
            {trailing ? null : <Icon name="chevron-right" color="textSecondary" />}
          </Touchable>
        ) : (
          <View
            accessible
            accessibilityLabel={t('social.user.rowLabel', { name, username: user.username })}
            style={{ flex: 1, flexDirection: 'row', alignItems: 'center', gap: spacing.md }}
          >
            <ProfileAvatar photo={user.avatar} name={name} size="md" decorative />
            <View style={{ flex: 1, gap: spacing.xxs }}>
              <Text variant="bodyStrong" numberOfLines={1}>
                {name}
              </Text>
              <Text variant="caption" color="textSecondary" numberOfLines={1}>
                {`@${user.username}`}
              </Text>
            </View>
          </View>
        )}
        {trailing}
      </View>
      {footer}
    </Card>
  );
}

/** Placeholder rows shaped like `UserRow` while a page loads. */
export function UserRowsSkeleton({
  label,
  count = 5,
  testID,
}: {
  label: string;
  count?: number;
  testID?: string;
}) {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={label} style={{ gap: spacing.md }}>
      {Array.from({ length: count }, (_, row) => (
        <Card key={row} padding="md">
          <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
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

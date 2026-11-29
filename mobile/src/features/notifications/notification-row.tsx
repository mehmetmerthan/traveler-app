import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { ProfileAvatar } from '@/features/profile/profile-images';
import { useFormat, useTranslate } from '@/lib/format/use-format';
import { Card, Icon, Skeleton, SkeletonGroup, Text, useTheme } from '@/ui';

import { isKnownType, typeAppearance, type NotificationItem } from './notification-model';
import { notificationSentence } from './notification-text';

export type NotificationRowProps = {
  notification: NotificationItem;
  onPress: () => void;
  testID?: string;
};

/**
 * One notification (NTF-3): the actor's avatar with a small type glyph (a round type glyph
 * where there is no actor), the sentence, the relative time and the read state. An unread row
 * has a tinted background and a dot; a read row is plain. The whole row is one control.
 */
export function NotificationRow({ notification, onPress, testID }: NotificationRowProps) {
  const { t } = useTranslation();
  const { translate, lang } = useTranslate();
  const format = useFormat();
  const { colors, spacing, sizes, radii, borderWidths } = useTheme();
  const sentence = notificationSentence(notification, translate, lang);
  const when = format.relative(notification.createdAt);
  const unread = !notification.isRead;
  const appearance = isKnownType(notification.type) ? typeAppearance[notification.type] : null;
  const actor = notification.actor;
  const name = actor ? `${actor.firstName} ${actor.lastName}`.trim() : '';
  const glyphSize = sizes.iconMd;

  const glyph = (
    <View
      style={{
        width: appearance && actor ? glyphSize - spacing.xs : sizes.avatarMd,
        height: appearance && actor ? glyphSize - spacing.xs : sizes.avatarMd,
        borderRadius: radii.pill,
        alignItems: 'center',
        justifyContent: 'center',
        backgroundColor: colors[appearance?.background ?? 'sunken'],
        ...(actor
          ? {
              position: 'absolute' as const,
              right: -spacing.xs,
              bottom: -spacing.xs,
              borderWidth: borderWidths.medium,
              borderColor: unread ? colors.primarySoft : colors.surface,
            }
          : {}),
      }}
    >
      <Icon
        name={appearance?.icon ?? 'bell-outline'}
        size={actor ? 'xs' : 'sm'}
        color={appearance?.tone ?? 'textSecondary'}
      />
    </View>
  );

  return (
    <Card
      testID={testID}
      padding="md"
      onPress={onPress}
      accessibilityLabel={`${sentence}. ${when}${unread ? `. ${t('notifications.unread')}` : ''}`}
      style={unread ? { backgroundColor: colors.primarySoft } : undefined}
    >
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
        <View style={{ width: sizes.avatarMd, height: sizes.avatarMd }}>
          {actor ? (
            <>
              <ProfileAvatar photo={actor.avatar} name={name} size="md" decorative />
              {glyph}
            </>
          ) : (
            glyph
          )}
        </View>
        <View style={{ flex: 1, gap: spacing.xxs }}>
          <Text variant={unread ? 'bodyStrong' : 'body'}>{sentence}</Text>
          <Text variant="caption" color={unread ? 'onPrimarySoft' : 'textSecondary'}>
            {when}
          </Text>
        </View>
        {unread ? (
          <View
            testID={testID ? `${testID}-unread` : undefined}
            style={{
              width: spacing.sm + spacing.xxs,
              height: spacing.sm + spacing.xxs,
              borderRadius: radii.pill,
              backgroundColor: colors.accent,
            }}
          />
        ) : null}
      </View>
    </Card>
  );
}

/** Placeholder rows shaped like `NotificationRow` while the first page loads. */
export function NotificationRowsSkeleton({
  label,
  count = 6,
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
              <Skeleton shape="line" width="80%" />
              <Skeleton shape="line" width="30%" />
            </View>
          </View>
        </Card>
      ))}
    </SkeletonGroup>
  );
}

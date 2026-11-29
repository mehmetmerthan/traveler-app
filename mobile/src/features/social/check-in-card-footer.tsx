import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import { Divider, Icon, Text, Touchable, useTheme } from '@/ui';

import { LikeButton, type LikeSource } from './like-button';

export type CardFooterSource = LikeSource & { commentCount: number };

/**
 * The footer of a check-in card in a list (FEED-3, FEED-4): the like control with its count and a
 * comments entry with its count that opens the check-in, where the conversation is. The counts
 * are the server's counters, never the length of a list.
 */
export function CheckInCardFooter({
  checkIn,
  onOpen,
  testID,
}: {
  checkIn: CardFooterSource;
  /** Opens the check-in. Defaults to the detail route. */
  onOpen?: () => void;
  testID?: string;
}) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing, sizes } = useTheme();
  const id = testID ?? `check-in-${checkIn.id}`;
  return (
    <View style={{ gap: spacing.xs }}>
      <Divider />
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.lg }}>
        <LikeButton checkIn={checkIn} testID={`${id}-like`} />
        <Touchable
          testID={`${id}-comments`}
          accessibilityRole="button"
          accessibilityLabel={t('social.comments.open')}
          accessibilityValue={{ text: format.count('format.units.comments', checkIn.commentCount) }}
          onPress={onOpen ?? (() => router.push(routes.checkIn(checkIn.id)))}
          style={{
            minHeight: sizes.touchTarget,
            minWidth: sizes.touchTarget,
            flexDirection: 'row',
            alignItems: 'center',
            gap: spacing.xs,
          }}
        >
          <Icon name="comment-outline" color="textSecondary" />
          {checkIn.commentCount > 0 ? (
            <Text variant="numeralSmall" color="textSecondary" testID={`${id}-comment-count`}>
              {format.number(checkIn.commentCount)}
            </Text>
          ) : null}
        </Touchable>
      </View>
    </View>
  );
}

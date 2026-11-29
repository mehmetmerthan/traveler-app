import { useApolloClient } from '@apollo/client/react';
import { useEffect, useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { Animated } from 'react-native';

import { useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { lightHaptic } from '@/lib/haptics';
import { Icon, Text, Touchable, useReduceMotion, useTheme, useToast } from '@/ui';

import { toggleLike } from './like-controller';

/** What a like control needs of a check-in: the server's own counters and the viewer's state. */
export type LikeSource = { id: string; likeCount: number; viewerHasLiked: boolean };

export type LikeButtonProps = {
  checkIn: LikeSource;
  /** The count beside the heart. Off where the count is its own control (the detail). */
  showCount?: boolean;
  testID?: string;
};

/**
 * The like control (FEED-3, BR-14.1): an outline heart that becomes a filled `accent` heart. A tap
 * changes the heart and the count at once and settles with the server in the background
 * (`toggleLike`); a failure puts the old state back and says why in a toast. Feedback: a light
 * haptic when liking, and a quick spring pop of the heart (`snappy`), none of it under reduce
 * motion. The state is always readable without the motion: filled against outline, and the
 * control announces "Like" or "Unlike" with its state.
 */
export function LikeButton({ checkIn, showCount = true, testID = 'like-button' }: LikeButtonProps) {
  const { t } = useTranslation();
  const format = useFormat();
  const client = useApolloClient();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const reduceMotion = useReduceMotion();
  const { spacing, sizes, motion } = useTheme();
  const [scale] = useState(() => new Animated.Value(1));
  const previous = useRef(checkIn.viewerHasLiked);
  const liked = checkIn.viewerHasLiked;

  useEffect(() => {
    const becameLiked = liked && !previous.current;
    previous.current = liked;
    if (!becameLiked || reduceMotion) return undefined;
    const { damping, stiffness, mass } = motion.springs.snappy;
    const pop = Animated.sequence([
      Animated.spring(scale, { toValue: 1.3, damping, stiffness, mass, useNativeDriver: true }),
      Animated.spring(scale, { toValue: 1, damping, stiffness, mass, useNativeDriver: true }),
    ]);
    pop.start();
    return () => {
      pop.stop();
      scale.setValue(1);
    };
  }, [liked, reduceMotion, scale, motion.springs.snappy]);

  const onPress = () => {
    const next = toggleLike(client, checkIn.id, (error) =>
      toast.show({ message: errorMessage(error), tone: 'error' }),
    );
    if (next) void lightHaptic();
  };

  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={t(liked ? 'social.like.unlike' : 'social.like.like')}
      accessibilityValue={{ text: format.count('format.units.likes', checkIn.likeCount) }}
      accessibilityState={{ selected: liked }}
      onPress={onPress}
      style={{
        minHeight: sizes.touchTarget,
        minWidth: sizes.touchTarget,
        flexDirection: 'row',
        alignItems: 'center',
        gap: spacing.xs,
      }}
    >
      <Animated.View style={{ transform: [{ scale }] }}>
        <Icon name={liked ? 'heart' : 'heart-outline'} color={liked ? 'accent' : 'textSecondary'} />
      </Animated.View>
      {showCount && checkIn.likeCount > 0 ? (
        <Text
          variant="numeralSmall"
          color={liked ? 'accent' : 'textSecondary'}
          testID={`${testID}-count`}
        >
          {format.number(checkIn.likeCount)}
        </Text>
      ) : null}
    </Touchable>
  );
}

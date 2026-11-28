import { Image } from 'expo-image';
import { useState, type ReactNode } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { useReduceMotion } from './use-reduce-motion';

export type CoverImageProps = {
  uri?: string | null;
  /** Request headers for the image (the bearer token for media served by the API). */
  headers?: Record<string, string>;
  /** Describes the image; omit and set `decorative` when the caption already says it. */
  accessibilityLabel?: string;
  decorative?: boolean;
  /** Title on the bottom scrim (text never sits directly on a photo). */
  title?: string;
  subtitle?: string;
  /** `cover` is 16:9, `photo` is 4:3, `square` is 1:1. */
  ratio?: 'cover' | 'photo' | 'square';
  rounded?: boolean;
  /** Extra content drawn over the image, such as a badge in a corner. */
  children?: ReactNode;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Fixed-ratio image with a sunken placeholder, a failure state and an optional titled scrim. */
export function CoverImage({
  uri,
  headers,
  accessibilityLabel,
  decorative = false,
  title,
  subtitle,
  ratio = 'cover',
  rounded = true,
  children,
  testID,
  style,
}: CoverImageProps) {
  const { t } = useTranslation();
  const { colors, spacing, radii, aspectRatios, motion } = useTheme();
  const reduceMotion = useReduceMotion();
  const [failedUri, setFailedUri] = useState<string | null>(null);
  const failed = !uri || failedUri === uri;

  return (
    <View
      testID={testID}
      accessible={!decorative && !title}
      accessibilityRole={decorative || title ? undefined : 'image'}
      accessibilityLabel={
        decorative ? undefined : (accessibilityLabel ?? (failed ? t('ui.imageFailed') : undefined))
      }
      style={[
        {
          width: '100%',
          aspectRatio: aspectRatios[ratio],
          overflow: 'hidden',
          backgroundColor: colors.sunken,
          alignItems: 'center',
          justifyContent: 'center',
        },
        rounded ? { borderRadius: radii.md, borderCurve: 'continuous' } : null,
        style,
      ]}
    >
      {failed ? (
        <Icon name="image-off-outline" size="lg" color="lockedIcon" />
      ) : (
        <Image
          testID={testID ? `${testID}-image` : undefined}
          source={{ uri, headers }}
          contentFit="cover"
          transition={reduceMotion ? 0 : motion.durations.fast}
          onError={() => setFailedUri(uri)}
          style={{ position: 'absolute', top: 0, right: 0, bottom: 0, left: 0 }}
        />
      )}
      {title ? (
        <View
          style={{
            position: 'absolute',
            left: 0,
            right: 0,
            bottom: 0,
            padding: spacing.md,
            gap: spacing.xxs,
            backgroundColor: colors.overlay,
          }}
        >
          <Text variant="title3" color="textInverse">
            {title}
          </Text>
          {subtitle ? (
            <Text variant="caption" color="textInverse">
              {subtitle}
            </Text>
          ) : null}
        </View>
      ) : null}
      {children}
    </View>
  );
}

import { Image } from 'expo-image';
import { useState } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import type { TextVariant } from '../theme/typography';
import { Icon } from './icon';
import { getInitials } from './initials';
import { Text } from './text';
import { useReduceMotion } from './use-reduce-motion';

export type AvatarSize = 'xs' | 'sm' | 'md' | 'lg' | 'xl';

export type AvatarProps = {
  /** Display name or username; used for the initials fallback and the accessibility label. */
  name?: string;
  /** Photo URL. Missing or failing photos fall back to initials. */
  uri?: string | null;
  /** Request headers for the image (the bearer token for media served by the API). */
  headers?: Record<string, string>;
  size?: AvatarSize;
  /** A 2 pt surface ring that separates overlapping avatars in a stack. */
  ring?: boolean;
  /** Hide from assistive technology when the name is read next to it anyway. */
  decorative?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const sizeKeys = {
  xs: 'avatarXs',
  sm: 'avatarSm',
  md: 'avatarMd',
  lg: 'avatarLg',
  xl: 'avatarXl',
} as const;

const initialsVariant: Record<AvatarSize, TextVariant> = {
  xs: 'caption',
  sm: 'caption',
  md: 'label',
  lg: 'title3',
  xl: 'title2',
};

/** Circular profile picture with a Turkish-aware initials fallback. */
export function Avatar({
  name,
  uri,
  headers,
  size = 'md',
  ring = false,
  decorative = false,
  testID,
  style,
}: AvatarProps) {
  const { t } = useTranslation();
  const { colors, sizes, radii, borderWidths, motion } = useTheme();
  const reduceMotion = useReduceMotion();
  const [failedUri, setFailedUri] = useState<string | null>(null);
  const diameter = sizes[sizeKeys[size]];
  const showImage = !!uri && failedUri !== uri;
  const initials = name ? getInitials(name) : '';
  // Fixed-size chrome: keep the glyphs from outgrowing the circle on the smallest sizes.
  const smallest = size === 'xs' || size === 'sm';

  return (
    <View
      testID={testID}
      accessible={!decorative}
      accessibilityRole={decorative ? undefined : 'image'}
      accessibilityLabel={decorative ? undefined : name ? t('ui.avatar', { name }) : undefined}
      accessibilityElementsHidden={decorative}
      importantForAccessibility={decorative ? 'no-hide-descendants' : 'auto'}
      style={[
        {
          width: diameter,
          height: diameter,
          borderRadius: radii.pill,
          overflow: 'hidden',
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: colors.primarySoft,
        },
        ring ? { borderWidth: borderWidths.medium, borderColor: colors.surface } : null,
        style,
      ]}
    >
      {showImage ? (
        <Image
          testID={testID ? `${testID}-image` : undefined}
          source={{ uri, headers }}
          contentFit="cover"
          transition={reduceMotion ? 0 : motion.durations.fast}
          onError={() => setFailedUri(uri)}
          style={{ width: diameter, height: diameter }}
        />
      ) : initials ? (
        <Text
          variant={initialsVariant[size]}
          color="onPrimarySoft"
          maxScale={smallest ? 1 : undefined}
        >
          {initials}
        </Text>
      ) : (
        <Icon name="account-outline" size={smallest ? 'xs' : 'md'} color="onPrimarySoft" />
      )}
    </View>
  );
}

import { View } from 'react-native';

import { Icon, useTheme } from '@/ui';

/** The round trophy emblem of a completed challenge (a challenge has no artwork of its own). */
export function ChallengeEmblem() {
  const { colors, sizes, radii } = useTheme();
  return (
    <View
      style={{
        width: sizes.avatarXl,
        height: sizes.avatarXl,
        borderRadius: radii.pill,
        alignItems: 'center',
        justifyContent: 'center',
        backgroundColor: colors.accentSoft,
      }}
    >
      <Icon name="trophy-outline" size="xl" color="onAccentSoft" />
    </View>
  );
}

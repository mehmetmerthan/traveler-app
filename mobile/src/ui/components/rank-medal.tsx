import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import type { ColorToken } from '../theme/colors';
import { useTheme } from '../theme/theme-provider';
import { Text } from './text';

export type RankMedalSize = 'sm' | 'md' | 'lg';

export type RankMedalProps = {
  rank: number;
  size?: RankMedalSize;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

const sizeKeys = { sm: 'avatarSm', md: 'avatarMd', lg: 'iconXl' } as const;
const medalColors: Record<number, ColorToken> = { 1: 'gold', 2: 'silver', 3: 'bronze' };

/**
 * Leaderboard rank. Ranks 1 to 3 are medals in gold, silver and bronze with a double ink ring
 * (the stamp motif) and a visible number, because rank colors alone fail 3:1 against surface.
 * Lower ranks are a plain number on a sunken disc.
 */
export function RankMedal({ rank, size = 'md', testID, style }: RankMedalProps) {
  const { t } = useTranslation();
  const { colors, sizes, spacing, radii, borderWidths } = useTheme();
  const diameter = sizes[sizeKeys[size]];
  const medal = medalColors[rank];

  return (
    <View
      testID={testID}
      accessible
      accessibilityLabel={t('ui.rank', { rank })}
      style={[
        {
          width: diameter,
          height: diameter,
          borderRadius: radii.pill,
          alignItems: 'center',
          justifyContent: 'center',
          backgroundColor: medal ? colors[medal] : colors.sunken,
        },
        medal ? { borderWidth: borderWidths.medium, borderColor: colors.onRank } : null,
        style,
      ]}
    >
      {medal ? (
        <View
          style={{
            position: 'absolute',
            top: spacing.xxs,
            right: spacing.xxs,
            bottom: spacing.xxs,
            left: spacing.xxs,
            borderRadius: radii.pill,
            borderWidth: borderWidths.hairline,
            borderColor: colors.onRank,
          }}
        />
      ) : null}
      <Text variant="numeralSmall" color={medal ? 'onRank' : 'textPrimary'} maxScale={1.2}>
        {rank}
      </Text>
    </View>
  );
}

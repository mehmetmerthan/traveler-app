import { View } from 'react-native';

import type { ColorToken } from '../theme/colors';
import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';

export type IconListProps = {
  /** Already localized lines, one per row. */
  items: readonly string[];
  /** The glyph in front of every line. */
  icon: IconName;
  iconColor?: ColorToken;
  testID?: string;
};

/** Plain-words consequences: one short sentence per row, each with the same small icon. */
export function IconList({ items, icon, iconColor = 'primary', testID }: IconListProps) {
  const { spacing } = useTheme();
  return (
    <View testID={testID} style={{ gap: spacing.sm }}>
      {items.map((item) => (
        <View key={item} style={{ flexDirection: 'row', gap: spacing.md }}>
          <Icon name={icon} size="md" color={iconColor} />
          <Text variant="body" style={{ flex: 1 }}>
            {item}
          </Text>
        </View>
      ))}
    </View>
  );
}

import { View, type StyleProp, type ViewStyle } from 'react-native';

import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { CounterBadge } from './counter-badge';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';
import { useInsets } from './use-insets';

export type TabBarItem = {
  key: string;
  /** Visible caption and accessibility label of the item. */
  label: string;
  icon: IconName;
  /** Glyph while selected (filled variant); defaults to `icon`. */
  activeIcon?: IconName;
  focused?: boolean;
  /** Count bubble over the icon, hidden at zero. */
  badgeCount?: number;
  /**
   * The dominant action (check-in): an accent disc with a surface ring, raised above the bar.
   * It never shows a caption and is never "focused": it opens a flow instead of a screen.
   */
  emphasis?: boolean;
  onPress: () => void;
  testID?: string;
};

export type TabBarProps = {
  items: readonly TabBarItem[];
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/**
 * Bottom navigation bar (DESIGN_SYSTEM 6.4, 9.4): up to five equal items, with one emphasized
 * center action. The disc stays inside the bar's own bounds, so Android can deliver its touches.
 */
export function TabBar({ items, testID, style }: TabBarProps) {
  const { colors, sizes, spacing, borderWidths, radii, elevation } = useTheme();
  const insets = useInsets();
  // Part of the disc rises above the bar surface; that strip belongs to the bar's own height.
  const rise = sizes.checkInButton - sizes.tabBarHeight / 2 - spacing.sm * 2;

  return (
    <View
      testID={testID}
      accessibilityRole="tablist"
      pointerEvents="box-none"
      style={[{ height: sizes.tabBarHeight + rise + insets.bottom }, style]}
    >
      <View
        style={{
          position: 'absolute',
          left: 0,
          right: 0,
          bottom: 0,
          top: rise,
          backgroundColor: colors.surface,
          borderTopWidth: borderWidths.hairline,
          borderTopColor: colors.borderSubtle,
          boxShadow: elevation.mid,
        }}
      />
      <View
        pointerEvents="box-none"
        style={{ flex: 1, flexDirection: 'row', paddingBottom: insets.bottom }}
      >
        {items.map((item) =>
          item.emphasis ? (
            <View key={item.key} style={{ flex: 1, alignItems: 'center' }} pointerEvents="box-none">
              <Touchable
                testID={item.testID}
                accessibilityRole="button"
                accessibilityLabel={item.label}
                feedback="scale"
                onPress={item.onPress}
                style={({ pressed }) => ({
                  width: sizes.checkInButton,
                  height: sizes.checkInButton,
                  borderRadius: radii.pill,
                  alignItems: 'center',
                  justifyContent: 'center',
                  backgroundColor: pressed ? colors.accentPressed : colors.accent,
                  borderWidth: borderWidths.ring,
                  borderColor: colors.surface,
                  boxShadow: elevation.high,
                })}
              >
                <Icon name={item.icon} size="lg" color="textInverse" />
              </Touchable>
            </View>
          ) : (
            <Touchable
              key={item.key}
              testID={item.testID}
              accessibilityRole="tab"
              accessibilityLabel={item.label}
              accessibilityState={{ selected: Boolean(item.focused) }}
              feedback="opacity"
              onPress={item.onPress}
              style={{
                flex: 1,
                marginTop: rise,
                minHeight: sizes.touchTarget,
                alignItems: 'center',
                justifyContent: 'center',
                gap: spacing.xxs,
              }}
            >
              <View>
                <Icon
                  name={item.focused ? (item.activeIcon ?? item.icon) : item.icon}
                  color={item.focused ? 'primary' : 'textSecondary'}
                />
                {item.badgeCount ? (
                  <CounterBadge
                    count={item.badgeCount}
                    style={{ position: 'absolute', top: -spacing.xs, left: spacing.md }}
                  />
                ) : null}
              </View>
              <Text variant="caption" color={item.focused ? 'primary' : 'textSecondary'}>
                {item.label}
              </Text>
            </Touchable>
          ),
        )}
      </View>
    </View>
  );
}

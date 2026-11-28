import { View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Text } from './text';
import { Touchable } from './touchable';

export type TabItem<T extends string> = {
  key: T;
  label: string;
  /** Optional count shown after the label, for example the number of check-ins. */
  count?: number;
};

export type TabsProps<T extends string> = {
  items: readonly TabItem<T>[];
  value: T;
  onChange: (key: T) => void;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** In-screen tabs (Overview / Check-ins). The caller renders the panel for the active key. */
export function Tabs<T extends string>({ items, value, onChange, testID, style }: TabsProps<T>) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, borderWidths } = useTheme();
  return (
    <View
      testID={testID}
      accessibilityRole="tablist"
      style={[
        {
          flexDirection: 'row',
          borderBottomWidth: borderWidths.hairline,
          borderBottomColor: colors.borderSubtle,
        },
        style,
      ]}
    >
      {items.map((item) => {
        const selected = item.key === value;
        const label =
          item.count === undefined
            ? item.label
            : t('ui.tab', { label: item.label, count: item.count });
        return (
          <Touchable
            key={item.key}
            accessibilityRole="tab"
            accessibilityLabel={label}
            accessibilityState={{ selected }}
            onPress={() => onChange(item.key)}
            feedback="opacity"
            style={{
              flex: 1,
              minHeight: sizes.touchTarget,
              paddingHorizontal: spacing.sm,
              alignItems: 'center',
              justifyContent: 'center',
              flexDirection: 'row',
              gap: spacing.xs,
              borderBottomWidth: borderWidths.medium,
              borderBottomColor: selected ? colors.primary : 'transparent',
              marginBottom: -borderWidths.hairline,
            }}
          >
            <Text variant="label" color={selected ? 'primary' : 'textSecondary'} align="center">
              {item.label}
            </Text>
            {item.count !== undefined ? (
              <Text variant="numeralSmall" color={selected ? 'primary' : 'textSecondary'}>
                {item.count}
              </Text>
            ) : null}
          </Touchable>
        );
      })}
    </View>
  );
}

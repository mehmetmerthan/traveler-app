import type { ReactNode } from 'react';
import { View, type StyleProp, type ViewStyle } from 'react-native';

import type { IconName } from '../theme/icons';
import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';

export type ListItemProps = {
  title: string;
  subtitle?: string;
  /** Leading glyph in a soft circle; use `leading` for avatars or custom content. */
  icon?: IconName;
  leading?: ReactNode;
  trailing?: ReactNode;
  /** Pressable rows show a forward chevron unless `trailing` is given. */
  onPress?: () => void;
  selected?: boolean;
  disabled?: boolean;
  /** Truncate the title to one line (the full text stays in the accessibility label). */
  singleLine?: boolean;
  accessibilityHint?: string;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Standard row: leading, title with optional subtitle, trailing. A divider is the caller's. */
export function ListItem({
  title,
  subtitle,
  icon,
  leading,
  trailing,
  onPress,
  selected = false,
  disabled = false,
  singleLine = false,
  accessibilityHint,
  testID,
  style,
}: ListItemProps) {
  const { colors, spacing, sizes, radii } = useTheme();
  const rowStyle: ViewStyle = {
    minHeight: sizes.touchTarget + spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    paddingVertical: spacing.md,
    paddingHorizontal: spacing.lg,
    backgroundColor: selected ? colors.primarySoft : colors.surface,
  };
  const label = subtitle ? `${title}, ${subtitle}` : title;

  const content = (
    <>
      {leading ??
        (icon ? (
          <View
            style={{
              width: sizes.avatarMd,
              height: sizes.avatarMd,
              borderRadius: radii.pill,
              alignItems: 'center',
              justifyContent: 'center',
              backgroundColor: selected ? colors.surface : colors.primarySoft,
            }}
          >
            <Icon name={icon} color="onPrimarySoft" />
          </View>
        ) : null)}
      <View style={{ flex: 1, gap: spacing.xxs }}>
        <Text
          variant="bodyStrong"
          color={disabled ? 'disabledText' : 'textPrimary'}
          numberOfLines={singleLine ? 1 : undefined}
        >
          {title}
        </Text>
        {subtitle ? (
          <Text
            variant="caption"
            color={disabled ? 'disabledText' : 'textSecondary'}
            numberOfLines={singleLine ? 1 : undefined}
          >
            {subtitle}
          </Text>
        ) : null}
      </View>
      {trailing ?? (onPress ? <Icon name="chevron-right" color="textSecondary" /> : null)}
    </>
  );

  if (!onPress) {
    return (
      <View
        testID={testID}
        accessible={singleLine}
        accessibilityLabel={singleLine ? label : undefined}
        style={[rowStyle, style]}
      >
        {content}
      </View>
    );
  }

  return (
    <Touchable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={label}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ selected, disabled }}
      disabled={disabled}
      onPress={onPress}
      feedback="opacity"
      style={[rowStyle, style]}
    >
      {content}
    </Touchable>
  );
}

import { useState, type ComponentRef, type Ref } from 'react';
import { TextInput, View, type StyleProp, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Touchable } from './touchable';

export type SearchFieldProps = {
  value: string;
  onChangeText: (text: string) => void;
  onSubmit?: (text: string) => void;
  onClear?: () => void;
  /** Defaults to the localized "Search". */
  placeholder?: string;
  autoFocus?: boolean;
  ref?: Ref<ComponentRef<typeof TextInput>>;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Search input on a `sunken` well with a magnifier and a clear button. */
export function SearchField({
  value,
  onChangeText,
  onSubmit,
  onClear,
  placeholder,
  autoFocus,
  ref,
  testID,
  style,
}: SearchFieldProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii, borderWidths, textStyles, maxFontSizeMultiplier } =
    useTheme();
  const [focused, setFocused] = useState(false);
  const hint = placeholder ?? t('ui.searchPlaceholder');

  return (
    <View
      style={[
        {
          flexDirection: 'row',
          alignItems: 'center',
          gap: spacing.sm,
          minHeight: sizes.inputHeight,
          paddingLeft: spacing.md,
          borderRadius: radii.pill,
          backgroundColor: colors.sunken,
          borderWidth: borderWidths.medium,
          borderColor: focused ? colors.primary : 'transparent',
        },
        style,
      ]}
    >
      <Icon name="magnify" color="textSecondary" />
      <TextInput
        ref={ref}
        testID={testID}
        value={value}
        onChangeText={onChangeText}
        onSubmitEditing={() => onSubmit?.(value)}
        onFocus={() => setFocused(true)}
        onBlur={() => setFocused(false)}
        autoFocus={autoFocus}
        placeholder={hint}
        // textTertiary fails 4.5:1 on sunken, so the placeholder uses textSecondary.
        placeholderTextColor={colors.textSecondary}
        selectionColor={colors.primary}
        returnKeyType="search"
        autoCapitalize="none"
        autoCorrect={false}
        maxFontSizeMultiplier={maxFontSizeMultiplier}
        accessibilityLabel={hint}
        accessibilityRole="search"
        style={[
          textStyles.bodyLarge,
          { flex: 1, color: colors.textPrimary, paddingVertical: spacing.sm },
        ]}
      />
      {value.length > 0 ? (
        <Touchable
          accessibilityRole="button"
          accessibilityLabel={t('ui.clear')}
          onPress={() => {
            onChangeText('');
            onClear?.();
          }}
          style={{
            width: sizes.touchTarget,
            height: sizes.touchTarget,
            alignItems: 'center',
            justifyContent: 'center',
          }}
        >
          <Icon name="close-circle" color="textSecondary" />
        </Touchable>
      ) : (
        <View style={{ width: spacing.md }} />
      )}
    </View>
  );
}

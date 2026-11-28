import { useState, type ComponentRef, type ReactNode, type Ref } from 'react';
import { TextInput, View, type StyleProp, type TextInputProps, type ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { useTheme } from '../theme/theme-provider';
import { Icon } from './icon';
import { Text } from './text';
import { Touchable } from './touchable';

export type TextFieldProps = Omit<TextInputProps, 'style' | 'editable' | 'secureTextEntry'> & {
  label: string;
  helper?: string;
  /** A localized error message; its presence puts the field in the error state. */
  error?: string;
  /** Password-style entry with a show/hide toggle. */
  secure?: boolean;
  disabled?: boolean;
  /** Shows a "count / limit" counter and caps the input. The caller supplies the limit. */
  counterLimit?: number;
  /** Minimum visible lines for multiline fields. */
  minLines?: number;
  ref?: Ref<ComponentRef<typeof TextInput>>;
  containerStyle?: StyleProp<ViewStyle>;
};

/** Labelled text input with helper, error, secure entry and disabled states. */
export function TextField({
  label,
  helper,
  error,
  secure = false,
  disabled = false,
  counterLimit,
  minLines,
  multiline = false,
  value,
  onFocus,
  onBlur,
  containerStyle,
  ref,
  ...rest
}: TextFieldProps) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii, borderWidths, textStyles, maxFontSizeMultiplier } =
    useTheme();
  const [focused, setFocused] = useState(false);
  const [revealed, setRevealed] = useState(false);

  const hasError = !!error;
  const active = (focused || hasError) && !disabled;
  const borderWidth = active ? borderWidths.medium : borderWidths.hairline;
  const borderColor = disabled
    ? colors.disabledBg
    : hasError
      ? colors.danger
      : focused
        ? colors.primary
        : colors.borderStrong;
  const count = typeof value === 'string' ? value.length : 0;
  const atLimit = counterLimit !== undefined && count >= counterLimit;
  const message = error ?? helper;

  return (
    <View style={[{ gap: spacing.xs }, containerStyle]}>
      <Text variant="label" color={disabled ? 'disabledText' : 'textPrimary'}>
        {label}
      </Text>
      <View
        style={{
          flexDirection: 'row',
          alignItems: multiline ? 'flex-start' : 'center',
          minHeight: multiline ? sizes.inputHeight * (minLines ?? 3) : sizes.inputHeight,
          borderRadius: radii.sm,
          borderCurve: 'continuous',
          borderWidth,
          borderColor,
          paddingHorizontal: spacing.md + borderWidths.medium - borderWidth,
          backgroundColor: disabled ? colors.disabledBg : colors.surface,
        }}
      >
        <TextInput
          ref={ref}
          {...rest}
          value={value}
          multiline={multiline}
          editable={!disabled}
          secureTextEntry={secure && !revealed}
          maxLength={counterLimit ?? rest.maxLength}
          maxFontSizeMultiplier={maxFontSizeMultiplier}
          placeholderTextColor={colors.textTertiary}
          selectionColor={colors.primary}
          accessibilityLabel={label}
          accessibilityHint={message}
          accessibilityState={{ disabled }}
          onFocus={(event) => {
            setFocused(true);
            onFocus?.(event);
          }}
          onBlur={(event) => {
            setFocused(false);
            onBlur?.(event);
          }}
          style={[
            textStyles.bodyLarge,
            {
              flex: 1,
              color: disabled ? colors.disabledText : colors.textPrimary,
              paddingVertical: spacing.md,
            },
            multiline ? { textAlignVertical: 'top' } : null,
          ]}
        />
        {secure ? (
          <Touchable
            accessibilityRole="button"
            accessibilityLabel={t(revealed ? 'ui.hidePassword' : 'ui.showPassword')}
            disabled={disabled}
            onPress={() => setRevealed((current) => !current)}
            style={{
              width: sizes.touchTarget,
              height: sizes.touchTarget,
              marginRight: -spacing.sm,
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Icon
              name={revealed ? 'eye-off-outline' : 'eye-outline'}
              color={disabled ? 'disabledText' : 'textSecondary'}
            />
          </Touchable>
        ) : null}
      </View>
      {message || counterLimit !== undefined ? (
        <View style={{ flexDirection: 'row', gap: spacing.sm, justifyContent: 'space-between' }}>
          <FieldMessage error={error} helper={helper} />
          {counterLimit !== undefined ? (
            <Text
              variant="caption"
              color={atLimit ? 'danger' : 'textSecondary'}
              accessibilityLabel={t('ui.characterCount', { count, max: counterLimit })}
              accessibilityLiveRegion={atLimit ? 'polite' : 'none'}
            >
              {count} / {counterLimit}
            </Text>
          ) : null}
        </View>
      ) : null}
    </View>
  );
}

function FieldMessage({ error, helper }: { error?: string; helper?: string }): ReactNode {
  const { spacing } = useTheme();
  if (error) {
    return (
      <View
        accessibilityLiveRegion="polite"
        style={{ flex: 1, flexDirection: 'row', gap: spacing.xs, alignItems: 'flex-start' }}
      >
        <Icon name="alert-circle-outline" size="sm" color="danger" />
        <Text variant="caption" color="danger" style={{ flex: 1 }}>
          {error}
        </Text>
      </View>
    );
  }
  if (helper) {
    return (
      <Text variant="caption" color="textSecondary" style={{ flex: 1 }}>
        {helper}
      </Text>
    );
  }
  return <View style={{ flex: 1 }} />;
}

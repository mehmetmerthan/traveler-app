import { useQuery } from '@apollo/client/react';
import { useTranslation } from 'react-i18next';
import { ActivityIndicator, Pressable, Text, View } from 'react-native';

import { useTheme } from '@/ui/theme';

import { PingQuery } from './system-queries';

/**
 * Sample screen proving the typed API path end to end: generated document -> Apollo -> UI.
 * Styled only with theme tokens; the shared component library (P1-02) replaces the raw
 * primitives used here.
 */
export function SystemStatusScreen() {
  const { t } = useTranslation();
  const { data, loading, refetch } = useQuery(PingQuery);
  const theme = useTheme();
  const { colors, spacing, sizes, textStyles, maxFontSizeMultiplier } = theme;

  const body = [textStyles.body, { color: colors.textPrimary }];

  return (
    <View
      style={{
        flex: 1,
        justifyContent: 'center',
        padding: sizes.screenPadding,
        gap: spacing.md,
        backgroundColor: colors.canvas,
      }}
    >
      <Text
        accessibilityRole="header"
        maxFontSizeMultiplier={maxFontSizeMultiplier}
        style={[textStyles.display, { color: colors.textPrimary }]}
      >
        {t('system.title')}
      </Text>
      <Text
        maxFontSizeMultiplier={maxFontSizeMultiplier}
        style={[textStyles.bodyLarge, { color: colors.textSecondary }]}
      >
        {t('system.subtitle')}
      </Text>

      {data ? (
        <View style={{ gap: spacing.xs }}>
          <Text testID="system-connected" style={body}>
            {t('system.connected', { message: data.ping })}
          </Text>
          <Text testID="system-version" style={body}>
            {t('system.serverVersion', { version: data.appInfo.serverVersion })}
          </Text>
        </View>
      ) : loading ? (
        <View
          accessibilityRole="progressbar"
          accessibilityLabel={t('system.loading')}
          style={{ gap: spacing.sm }}
        >
          <ActivityIndicator color={colors.primary} />
          <Text style={body}>{t('system.loading')}</Text>
        </View>
      ) : (
        <View accessibilityRole="alert" style={{ gap: spacing.sm }}>
          <Text style={[textStyles.title3, { color: colors.danger }]}>
            {t('system.errorTitle')}
          </Text>
          <Text style={body}>{t('system.errorBody')}</Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={t('system.retry')}
            onPress={() => void refetch()}
            style={{
              minHeight: sizes.touchTarget,
              justifyContent: 'center',
              alignItems: 'center',
              marginTop: spacing.md,
            }}
          >
            <Text style={[textStyles.label, { color: colors.primary }]}>{t('system.retry')}</Text>
          </Pressable>
        </View>
      )}
    </View>
  );
}

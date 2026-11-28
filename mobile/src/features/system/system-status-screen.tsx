import { useQuery } from '@apollo/client/react';
import { useTranslation } from 'react-i18next';
import { ActivityIndicator, Pressable, StyleSheet, Text, View } from 'react-native';

import { PingQuery } from './system-queries';

/**
 * Sample screen proving the typed API path end to end: generated document -> Apollo -> UI.
 * Styling is deliberately minimal; the design system arrives in P1-01 and replaces it.
 */
export function SystemStatusScreen() {
  const { t } = useTranslation();
  const { data, loading, refetch } = useQuery(PingQuery);

  return (
    <View style={styles.container}>
      <Text accessibilityRole="header" style={styles.title}>
        {t('system.title')}
      </Text>
      <Text style={styles.subtitle}>{t('system.subtitle')}</Text>

      {data ? (
        <View>
          <Text testID="system-connected">{t('system.connected', { message: data.ping })}</Text>
          <Text testID="system-version">
            {t('system.serverVersion', { version: data.appInfo.serverVersion })}
          </Text>
        </View>
      ) : loading ? (
        <View accessibilityRole="progressbar" accessibilityLabel={t('system.loading')}>
          <ActivityIndicator />
          <Text>{t('system.loading')}</Text>
        </View>
      ) : (
        <View accessibilityRole="alert">
          <Text style={styles.errorTitle}>{t('system.errorTitle')}</Text>
          <Text>{t('system.errorBody')}</Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={t('system.retry')}
            onPress={() => void refetch()}
            style={styles.button}
          >
            <Text style={styles.buttonText}>{t('system.retry')}</Text>
          </Pressable>
        </View>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, justifyContent: 'center', padding: 24, gap: 12 },
  title: { fontSize: 28, fontWeight: '700' },
  subtitle: { fontSize: 16, opacity: 0.7 },
  errorTitle: { fontSize: 18, fontWeight: '600' },
  button: { minHeight: 44, justifyContent: 'center', alignItems: 'center', marginTop: 12 },
  buttonText: { fontSize: 16, fontWeight: '600' },
});

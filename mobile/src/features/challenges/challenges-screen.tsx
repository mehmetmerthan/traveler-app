import { Stack } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { Screen, Tabs, useTheme } from '@/ui';

type ChallengeTab = 'active' | 'completed' | 'past';

/** Challenges with the Active, Completed and Past panels (NAV-4 entry from Home and Profile). */
export function ChallengesScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const [tab, setTab] = useState<ChallengeTab>('active');

  return (
    <>
      <Stack.Screen options={{ title: t('screens.challenges.title') }} />
      <Screen edges={['bottom']} testID="screen-challenges">
        <Tabs
          items={[
            { key: 'active', label: t('challenges.active') },
            { key: 'completed', label: t('challenges.completed') },
            { key: 'past', label: t('challenges.past') },
          ]}
          value={tab}
          onChange={setTab}
        />
        <View style={{ paddingTop: spacing.xl }}>
          {tab === 'active' ? (
            <PlaceholderScreen id="challengesActive" icon="flag-checkered" embedded />
          ) : tab === 'completed' ? (
            <PlaceholderScreen id="challengesCompleted" icon="check-decagram-outline" embedded />
          ) : (
            <PlaceholderScreen id="challengesPast" icon="history" embedded />
          )}
        </View>
      </Screen>
    </>
  );
}

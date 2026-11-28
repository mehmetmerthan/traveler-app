import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import { Screen, ScreenHeader, SearchField, useTheme } from '@/ui';

/** Explore tab: the search field leads to the search results screen. */
export function ExploreScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const [query, setQuery] = useState('');

  const submit = (text: string) => {
    const trimmed = text.trim();
    if (trimmed.length > 0) router.push(routes.search(trimmed));
  };

  return (
    <Screen edges={['top']} testID="screen-explore">
      <ScreenHeader title={t('nav.explore')} />
      <View style={{ gap: spacing.lg }}>
        <SearchField
          testID="explore-search"
          value={query}
          onChangeText={setQuery}
          onSubmit={submit}
          onClear={() => setQuery('')}
          placeholder={t('shell.searchPlaceholder')}
        />
        <PlaceholderScreen id="explore" icon="compass-outline" embedded />
      </View>
    </Screen>
  );
}

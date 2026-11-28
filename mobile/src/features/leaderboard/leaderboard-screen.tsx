import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import { IconButton, Screen, ScreenHeader } from '@/ui';

/** Leaderboard tab; the filter button opens the filters sheet. */
export function LeaderboardScreen() {
  const { t } = useTranslation();
  return (
    <Screen edges={['top']} testID="screen-leaderboard">
      <ScreenHeader
        title={t('nav.leaderboard')}
        trailing={
          <IconButton
            testID="leaderboard-filters"
            icon="tune-variant"
            label={t('shell.filters')}
            onPress={() => router.push(routes.leaderboardFilters)}
          />
        }
      />
      <PlaceholderScreen id="leaderboard" icon="trophy-outline" embedded />
    </Screen>
  );
}

export function LeaderboardFiltersScreen() {
  return <PlaceholderScreen id="leaderboardFilters" icon="tune-variant" closable />;
}

import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';

import { routes } from '@/lib/routes';
import { Card, ListItem } from '@/ui';

/** Entry point to Challenges (NAV-4), shown on Home and on the Profile overview. */
export function ChallengesEntry() {
  const { t } = useTranslation();
  return (
    <Card>
      <ListItem
        testID="challenges-entry"
        icon="flag-checkered"
        title={t('shell.challenges')}
        subtitle={t('shell.challengesHint')}
        onPress={() => router.push(routes.challenges)}
      />
    </Card>
  );
}

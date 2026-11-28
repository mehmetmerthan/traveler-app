import { router, type Href } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useSession } from '@/features/auth/session-store';
import { ChallengesEntry } from '@/features/challenges/challenges-entry';
import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import {
  Card,
  Divider,
  IconButton,
  ListItem,
  Screen,
  ScreenHeader,
  Tabs,
  useTheme,
  type IconName,
} from '@/ui';

type ProfileTab = 'overview' | 'checkIns';

/** Own profile tab: Overview and Check-ins panels, the settings button and the entry lists. */
export function ProfileScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const { userId } = useSession();
  const [tab, setTab] = useState<ProfileTab>('overview');
  const me = userId ?? '';

  const entries: { key: string; icon: IconName; label: string; href: Href }[] = [
    { key: 'badges', icon: 'medal-outline', label: t('shell.badges'), href: routes.badges },
    { key: 'map', icon: 'map-outline', label: t('shell.visitMap'), href: routes.visitMap(me) },
    {
      key: 'stats',
      icon: 'chart-line',
      label: t('shell.statistics'),
      href: routes.statistics(me),
    },
    {
      key: 'followers',
      icon: 'account-multiple-outline',
      label: t('shell.followers'),
      href: routes.followers(me),
    },
    {
      key: 'following',
      icon: 'account-arrow-right-outline',
      label: t('shell.following'),
      href: routes.following(me),
    },
    {
      key: 'requests',
      icon: 'account-clock-outline',
      label: t('shell.followRequests'),
      href: routes.followRequests,
    },
    {
      key: 'edit',
      icon: 'account-edit-outline',
      label: t('shell.editProfile'),
      href: routes.editProfile,
    },
  ];

  return (
    <Screen edges={['top']} testID="screen-profile">
      <ScreenHeader
        title={t('nav.profile')}
        trailing={
          <IconButton
            testID="profile-settings"
            icon="cog-outline"
            label={t('shell.settings')}
            onPress={() => router.push(routes.settings)}
          />
        }
      />
      <Tabs
        items={[
          { key: 'overview', label: t('shell.tabOverview') },
          { key: 'checkIns', label: t('shell.tabCheckIns') },
        ]}
        value={tab}
        onChange={setTab}
      />
      {tab === 'overview' ? (
        <View style={{ gap: spacing.lg, paddingTop: spacing.lg }}>
          <PlaceholderScreen id="profileOverview" icon="account-outline" embedded />
          <ChallengesEntry />
          <Card>
            {entries.map((entry, index) => (
              <View key={entry.key}>
                {index > 0 ? <Divider inset="xxxl" /> : null}
                <ListItem
                  testID={`profile-entry-${entry.key}`}
                  icon={entry.icon}
                  title={entry.label}
                  onPress={() => router.push(entry.href)}
                />
              </View>
            ))}
          </Card>
        </View>
      ) : (
        <PlaceholderScreen id="profileCheckIns" icon="map-marker-check-outline" embedded />
      )}
    </Screen>
  );
}

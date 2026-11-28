import { router } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import { ActionSheet, IconButton } from '@/ui';

/** Another traveler's profile. The more menu holds the safety actions (Report, Block). */
export function UserScreen({ userId }: { userId: string }) {
  const { t } = useTranslation();
  const [menuOpen, setMenuOpen] = useState(false);

  return (
    <>
      <PlaceholderScreen
        id="user"
        icon="account-outline"
        headerRight={() => (
          <IconButton
            testID="user-more"
            icon="dots-horizontal"
            label={t('shell.moreActions')}
            onPress={() => setMenuOpen(true)}
          />
        )}
      />
      <ActionSheet
        visible={menuOpen}
        onClose={() => setMenuOpen(false)}
        actions={[
          {
            key: 'report',
            label: t('shell.report'),
            icon: 'flag-outline',
            onPress: () => router.push(routes.report('USER', userId)),
          },
          {
            key: 'block',
            label: t('shell.block'),
            icon: 'cancel',
            destructive: true,
            onPress: () => router.push(routes.block(userId)),
          },
        ]}
      />
    </>
  );
}

export function EditProfileScreen() {
  const { t } = useTranslation();
  return (
    <PlaceholderScreen
      id="editProfile"
      icon="account-edit-outline"
      actions={[
        {
          label: t('shell.hometown'),
          href: routes.hometown,
          icon: 'home-city-outline',
          variant: 'secondary',
        },
      ]}
    />
  );
}

export function HometownScreen() {
  return <PlaceholderScreen id="hometown" icon="home-city-outline" />;
}

export function StatisticsScreen() {
  return <PlaceholderScreen id="statistics" icon="chart-line" />;
}

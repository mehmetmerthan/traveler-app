import { router, Stack, type Href } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useAuth } from '@/features/auth/auth-provider';
import { PlaceholderScreen } from '@/features/shell/placeholder-screen';
import { routes } from '@/lib/routes';
import { Button, Card, Divider, ListItem, Screen, Text, useTheme, type IconName } from '@/ui';

type SettingsEntry = {
  id: string;
  icon: IconName;
  title: string;
  href: Href;
  destructive?: boolean;
};

/** Settings home: every settings screen is one tap away, grouped as in DESIGN_SYSTEM section 10. */
export function SettingsHomeScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const auth = useAuth();
  const [signingOut, setSigningOut] = useState(false);

  const groups: { key: string; entries: SettingsEntry[] }[] = [
    {
      key: 'you',
      entries: [
        {
          id: 'account',
          icon: 'account-outline',
          title: t('screens.settingsAccount.title'),
          href: routes.settingsAccount,
        },
        {
          id: 'password',
          icon: 'lock-outline',
          title: t('screens.settingsPassword.title'),
          href: routes.settingsPassword,
        },
        {
          id: 'privacy',
          icon: 'shield-account-outline',
          title: t('screens.settingsPrivacy.title'),
          href: routes.settingsPrivacy,
        },
        {
          id: 'notifications',
          icon: 'bell-outline',
          title: t('screens.settingsNotifications.title'),
          href: routes.settingsNotifications,
        },
        {
          id: 'blocked',
          icon: 'account-cancel-outline',
          title: t('screens.settingsBlocked.title'),
          href: routes.settingsBlocked,
        },
      ],
    },
    {
      key: 'app',
      entries: [
        {
          id: 'language',
          icon: 'translate',
          title: t('screens.settingsLanguage.title'),
          href: routes.settingsLanguage,
        },
        {
          id: 'help',
          icon: 'lifebuoy',
          title: t('screens.settingsHelp.title'),
          href: routes.settingsHelp,
        },
        {
          id: 'feedback',
          icon: 'message-text-outline',
          title: t('screens.settingsFeedback.title'),
          href: routes.settingsFeedback,
        },
      ],
    },
    {
      key: 'about',
      entries: [
        {
          id: 'privacy-policy',
          icon: 'file-document-outline',
          title: t('screens.settingsPrivacyPolicy.title'),
          href: routes.settingsPrivacyPolicy,
        },
        {
          id: 'terms',
          icon: 'text-box-outline',
          title: t('screens.settingsTerms.title'),
          href: routes.settingsTerms,
        },
      ],
    },
    {
      key: 'danger',
      entries: [
        {
          id: 'delete-account',
          icon: 'delete-outline',
          title: t('screens.settingsDeleteAccount.title'),
          href: routes.settingsDeleteAccount,
          destructive: true,
        },
      ],
    },
  ];

  return (
    <>
      <Stack.Screen options={{ title: t('screens.settings.title') }} />
      <Screen edges={['bottom']} testID="screen-settings">
        <View style={{ gap: spacing.xl, paddingTop: spacing.md }}>
          {groups.map((group) => (
            <View key={group.key} style={{ gap: spacing.sm }}>
              <Text variant="label" color="textSecondary" accessibilityRole="header">
                {t(`settingsGroups.${group.key}`)}
              </Text>
              <Card>
                {group.entries.map((entry, index) => (
                  <View key={entry.id}>
                    {index > 0 ? <Divider inset="xxxl" /> : null}
                    <ListItem
                      testID={`settings-entry-${entry.id}`}
                      icon={entry.icon}
                      title={entry.title}
                      onPress={() => router.push(entry.href)}
                    />
                  </View>
                ))}
              </Card>
            </View>
          ))}
          <Button
            testID="settings-sign-out"
            label={t('shell.signOut')}
            icon="logout"
            variant="secondary"
            fullWidth
            loading={signingOut}
            onPress={() => {
              if (signingOut) return;
              setSigningOut(true);
              void auth.signOut().finally(() => setSigningOut(false));
            }}
          />
        </View>
      </Screen>
    </>
  );
}

export function AccountInfoScreen() {
  return <PlaceholderScreen id="settingsAccount" icon="account-outline" />;
}
export function ChangePasswordScreen() {
  return <PlaceholderScreen id="settingsPassword" icon="lock-outline" />;
}
export function PrivacySettingsScreen() {
  return <PlaceholderScreen id="settingsPrivacy" icon="shield-account-outline" />;
}
export function NotificationPreferencesScreen() {
  return <PlaceholderScreen id="settingsNotifications" icon="bell-outline" />;
}
export function LanguageScreen() {
  return <PlaceholderScreen id="settingsLanguage" icon="translate" />;
}
export function BlockedUsersScreen() {
  return <PlaceholderScreen id="settingsBlocked" icon="account-cancel-outline" />;
}
export function HelpScreen() {
  return <PlaceholderScreen id="settingsHelp" icon="lifebuoy" />;
}
export function FeedbackScreen() {
  return <PlaceholderScreen id="settingsFeedback" icon="message-text-outline" />;
}
export function PrivacyPolicyScreen() {
  return <PlaceholderScreen id="settingsPrivacyPolicy" icon="file-document-outline" />;
}
export function TermsScreen() {
  return <PlaceholderScreen id="settingsTerms" icon="text-box-outline" />;
}
export function DeleteAccountScreen() {
  return <PlaceholderScreen id="settingsDeleteAccount" icon="delete-outline" />;
}

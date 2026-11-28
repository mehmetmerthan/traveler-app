import { router, Stack, type Href } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { Button, EmptyState, IconButton, Screen, useTheme, type IconName } from '@/ui';

/** Ids of the screens whose copy lives under `screens.<id>` in the locale files. */
export const placeholderIds = [
  'signIn',
  'register',
  'verifyEmail',
  'forgotPassword',
  'resetPassword',
  'home',
  'explore',
  'leaderboard',
  'profileOverview',
  'profileCheckIns',
  'nearby',
  'compose',
  'result',
  'checkInDetail',
  'checkInEdit',
  'likers',
  'photoViewer',
  'place',
  'city',
  'search',
  'user',
  'editProfile',
  'hometown',
  'followers',
  'following',
  'followRequests',
  'visitMap',
  'statistics',
  'badges',
  'badge',
  'challenges',
  'challengesActive',
  'challengesCompleted',
  'challengesPast',
  'leaderboardFilters',
  'notifications',
  'settingsAccount',
  'settingsPassword',
  'settingsPrivacy',
  'settingsNotifications',
  'settingsLanguage',
  'settingsBlocked',
  'settingsHelp',
  'settingsFeedback',
  'settingsPrivacyPolicy',
  'settingsTerms',
  'settingsDeleteAccount',
  'report',
  'block',
] as const;

export type PlaceholderId = (typeof placeholderIds)[number];

export type PlaceholderAction = {
  label: string;
  href: Href;
  icon?: IconName;
  variant?: 'primary' | 'secondary' | 'ghost';
};

export type PlaceholderScreenProps = {
  id: PlaceholderId;
  icon: IconName;
  /** Real navigation targets only; a control with no destination is omitted. */
  actions?: readonly PlaceholderAction[];
  /** Presented as a modal route: adds a close button to the header that goes back. */
  closable?: boolean;
  /** Sets the native header title from `screens.<id>.title`. Off for panels inside another screen. */
  nativeHeader?: boolean;
  /** Extra header actions (for example a "more" button). Overrides the close button. */
  headerRight?: () => ReactNode;
  /** Skip the Screen wrapper (panels inside another screen). */
  embedded?: boolean;
  children?: ReactNode;
};

/**
 * Designed stand-in for a screen whose feature task has not landed yet: real `Screen`, the
 * localized title in the native header, and an `EmptyState` that says truthfully what will
 * appear. The owning feature task replaces the body and keeps the route file.
 */
export function PlaceholderScreen({
  id,
  icon,
  actions = [],
  closable = false,
  nativeHeader = true,
  embedded = false,
  headerRight,
  children,
}: PlaceholderScreenProps) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const title = t(`screens.${id}.title`);
  const [first, ...rest] = actions;

  const body = (
    <View style={{ flex: embedded ? undefined : 1, justifyContent: 'center', gap: spacing.md }}>
      <EmptyState
        icon={icon}
        title={title}
        body={t(`screens.${id}.body`)}
        action={
          first
            ? {
                label: first.label,
                icon: first.icon,
                variant: first.variant,
                onPress: () => router.push(first.href),
              }
            : undefined
        }
      />
      {rest.map((action) => (
        <Button
          key={action.label}
          label={action.label}
          icon={action.icon}
          variant={action.variant ?? 'ghost'}
          onPress={() => router.push(action.href)}
        />
      ))}
      {children}
    </View>
  );

  if (embedded) return body;

  return (
    <>
      {nativeHeader ? (
        <Stack.Screen
          options={{
            title,
            ...(headerRight
              ? { headerRight }
              : closable
                ? {
                    headerRight: () => (
                      <IconButton
                        icon="close"
                        label={t('nav.close')}
                        onPress={() => router.back()}
                      />
                    ),
                  }
                : null),
          }}
        />
      ) : null}
      <Screen edges={nativeHeader ? ['bottom'] : ['top', 'bottom']} testID={`screen-${id}`}>
        {body}
      </Screen>
    </>
  );
}

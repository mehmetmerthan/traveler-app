import { useApolloClient, useMutation, useQuery } from '@apollo/client/react';
import { useRef, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { SetProfilePrivacyDocument } from '@/features/profile/profile-operations';
import { useOwnProfile } from '@/features/profile/use-own-profile';
import { DataState, useRefresh } from '@/features/system/data-state';
import { useErrorMessage } from '@/lib/api';
import { languages } from '@/lib/i18n/languages';
import {
  Card,
  Dialog,
  Divider,
  Icon,
  ListItem,
  Skeleton,
  SkeletonGroup,
  Switch,
  Text,
  ThemedRefreshControl,
  useTheme,
  useToast,
  type IconName,
} from '@/ui';

import { SettingsScreenFrame } from './settings-frame';
import {
  NotificationPreferencesDocument,
  UpdateNotificationPreferenceDocument,
} from './settings-operations';
import { useLanguageSwitch } from './use-language-switch';

function RowsSkeleton({ testID, rows }: { testID: string; rows: number }) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={t('ui.loading')} style={{ gap: spacing.md }}>
      {Array.from({ length: rows }, (_, index) => (
        <Skeleton key={index} shape="block" height={sizes.buttonHeightLg} />
      ))}
    </SkeletonGroup>
  );
}

/** Bullet list of plain-words consequences, each with its own icon. */
function Consequences({
  testID,
  items,
  icon,
}: {
  testID: string;
  items: string[];
  icon: IconName;
}) {
  const { spacing } = useTheme();
  return (
    <View testID={testID} style={{ gap: spacing.sm }}>
      {items.map((item) => (
        <View key={item} style={{ flexDirection: 'row', gap: spacing.md }}>
          <Icon name={icon} size="md" color="primary" />
          <Text variant="body" style={{ flex: 1 }}>
            {item}
          </Text>
        </View>
      ))}
    </View>
  );
}

/**
 * Privacy (PRV-1, BR-12): one toggle and what it means, in plain words (BR-12.7). Going public
 * accepts every pending follow request (BR-12.6), so it asks first.
 */
export function PrivacySettingsScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const client = useApolloClient();
  const toast = useToast();
  const message = useErrorMessage();
  const { account, loading, error, refetch } = useOwnProfile();
  const { refreshing, onRefresh } = useRefresh(refetch);
  const [pending, setPending] = useState<boolean | null>(null);
  const [confirmPublic, setConfirmPublic] = useState(false);
  const inFlight = useRef(false);

  async function apply(isPrivate: boolean) {
    if (inFlight.current) return;
    inFlight.current = true;
    setPending(isPrivate);
    try {
      await client.mutate({
        mutation: SetProfilePrivacyDocument,
        variables: { input: { isPrivate } },
      });
      toast.show({
        message: isPrivate ? t('settings.privacy.nowPrivate') : t('settings.privacy.nowPublic'),
        tone: 'success',
      });
    } catch (failure) {
      toast.show({ message: message(failure), tone: 'error' });
    } finally {
      inFlight.current = false;
      setPending(null);
    }
  }

  return (
    <SettingsScreenFrame
      id="settingsPrivacy"
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
    >
      <View style={{ paddingTop: spacing.md }}>
        <DataState
          data={account}
          loading={loading}
          error={error}
          onRetry={() => void refetch().catch(() => undefined)}
          skeleton={<RowsSkeleton testID="privacy-skeleton" rows={3} />}
        >
          {(me) => {
            const isPrivate = pending ?? me.profile.isPrivate;
            return (
              <View style={{ gap: spacing.xl }}>
                <Card padding="none">
                  <ListItem
                    testID="privacy-row"
                    icon="shield-lock-outline"
                    title={t('settings.privacy.toggle')}
                    subtitle={
                      isPrivate ? t('settings.privacy.stateOn') : t('settings.privacy.stateOff')
                    }
                    trailing={
                      <Switch
                        testID="privacy-switch"
                        label={t('settings.privacy.toggle')}
                        value={isPrivate}
                        disabled={pending !== null}
                        onValueChange={(next) => {
                          if (next) void apply(true);
                          else setConfirmPublic(true);
                        }}
                      />
                    }
                  />
                </Card>
                <View style={{ gap: spacing.md }}>
                  <Text variant="title3" accessibilityRole="header">
                    {isPrivate
                      ? t('settings.privacy.privateTitle')
                      : t('settings.privacy.publicTitle')}
                  </Text>
                  <Consequences
                    testID="privacy-consequences"
                    icon={isPrivate ? 'lock-outline' : 'earth'}
                    items={
                      isPrivate
                        ? [
                            t('settings.privacy.private.requests'),
                            t('settings.privacy.private.content'),
                            t('settings.privacy.private.basics'),
                            t('settings.privacy.private.followers'),
                          ]
                        : [
                            t('settings.privacy.public.follow'),
                            t('settings.privacy.public.content'),
                            t('settings.privacy.public.switch'),
                          ]
                    }
                  />
                </View>
                <Dialog
                  testID="privacy-dialog"
                  visible={confirmPublic}
                  title={t('settings.privacy.publicDialogTitle')}
                  message={t('settings.privacy.publicDialogBody')}
                  confirmLabel={t('settings.privacy.publicDialogConfirm')}
                  onCancel={() => setConfirmPublic(false)}
                  onConfirm={() => {
                    setConfirmPublic(false);
                    void apply(false);
                  }}
                />
              </View>
            );
          }}
        </DataState>
      </View>
    </SettingsScreenFrame>
  );
}

type PreferenceType = string;

/**
 * Notification preferences (SET-2): one push switch per type. A switch flips at once and rolls
 * back with a message if the server refuses (the in-app list is always kept, BR-15.5).
 */
export function NotificationPreferencesScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const toast = useToast();
  const message = useErrorMessage();
  const { data, loading, error, refetch } = useQuery(NotificationPreferencesDocument, {
    notifyOnNetworkStatusChange: true,
  });
  const { refreshing, onRefresh } = useRefresh(refetch);
  const [update] = useMutation(UpdateNotificationPreferenceDocument);
  const [overrides, setOverrides] = useState<Record<PreferenceType, boolean>>({});

  function clearOverride(type: PreferenceType) {
    setOverrides((current) => {
      const { [type]: _removed, ...rest } = current;
      return rest;
    });
  }

  async function toggle(type: PreferenceType, pushEnabled: boolean) {
    setOverrides((current) => ({ ...current, [type]: pushEnabled }));
    try {
      await update({
        variables: { input: { type: type as 'NEW_FOLLOWER', pushEnabled } },
        update: (cache, result) => {
          const preferences = result.data?.updateNotificationPreference.preferences;
          if (preferences) {
            cache.writeQuery({
              query: NotificationPreferencesDocument,
              data: { notificationPreferences: preferences },
            });
          }
        },
      });
    } catch (failure) {
      toast.show({ message: message(failure), tone: 'error' });
    } finally {
      clearOverride(type);
    }
  }

  return (
    <SettingsScreenFrame
      id="settingsNotifications"
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
    >
      <View style={{ paddingTop: spacing.md }}>
        <DataState
          data={data?.notificationPreferences}
          loading={loading}
          error={error}
          onRetry={() => void refetch().catch(() => undefined)}
          skeleton={<RowsSkeleton testID="notifications-skeleton" rows={8} />}
        >
          {(preferences) => (
            <View style={{ gap: spacing.lg }}>
              <Text variant="body" color="textSecondary">
                {t('settings.notifications.intro')}
              </Text>
              <Card padding="none" testID="notification-list">
                {preferences.map((preference, index) => {
                  const enabled = overrides[preference.type] ?? preference.pushEnabled;
                  const name = t(`settings.notifications.types.${preference.type}.title`, {
                    defaultValue: preference.type,
                  });
                  return (
                    <View key={preference.type}>
                      {index > 0 ? <Divider inset="lg" /> : null}
                      <ListItem
                        testID={`notification-${preference.type}`}
                        title={name}
                        subtitle={t(`settings.notifications.types.${preference.type}.body`, {
                          defaultValue: '',
                        })}
                        trailing={
                          <Switch
                            testID={`notification-switch-${preference.type}`}
                            label={name}
                            value={enabled}
                            onValueChange={(next) => void toggle(preference.type, next)}
                          />
                        }
                      />
                    </View>
                  );
                })}
              </Card>
            </View>
          )}
        </DataState>
      </View>
    </SettingsScreenFrame>
  );
}

/** Language: Turkish or English, applied immediately across the whole app. */
export function LanguageScreen() {
  const { t, i18n } = useTranslation();
  const { spacing } = useTheme();
  const switchLanguage = useLanguageSwitch();
  const options = Object.keys(languages) as (keyof typeof languages)[];

  return (
    <SettingsScreenFrame id="settingsLanguage">
      <View style={{ gap: spacing.lg, paddingTop: spacing.md }}>
        <Text variant="body" color="textSecondary">
          {t('settings.language.intro')}
        </Text>
        <Card padding="none">
          {options.map((code, index) => {
            const selected = i18n.language === code;
            return (
              <View key={code}>
                {index > 0 ? <Divider inset="lg" /> : null}
                <ListItem
                  testID={`language-${code}`}
                  title={t(`settings.language.names.${code}`)}
                  selected={selected}
                  trailing={
                    selected ? (
                      <Icon name="check-circle" size="md" color="primary" />
                    ) : (
                      <Icon name="circle-outline" size="md" color="textTertiary" />
                    )
                  }
                  onPress={() => void switchLanguage(code)}
                />
              </View>
            );
          })}
        </Card>
      </View>
    </SettingsScreenFrame>
  );
}

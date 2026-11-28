import { zodResolver } from '@hookform/resolvers/zod';
import { router } from 'expo-router';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { FormBanner } from '@/features/auth/auth-form-parts';
import { useAuth } from '@/features/auth/auth-provider';
import { mapSubmitError } from '@/features/auth/submit-errors';
import { useOwnProfile } from '@/features/profile/use-own-profile';
import { DataState, useRefresh } from '@/features/system/data-state';
import { useSingleFlight } from '@/features/system/use-single-flight';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  Button,
  Card,
  Dialog,
  Divider,
  FormField,
  Icon,
  ListItem,
  Skeleton,
  SkeletonGroup,
  Tag,
  Text,
  TextField,
  ThemedRefreshControl,
  useTheme,
  useToast,
  type IconName,
} from '@/ui';

import { SettingsScreenFrame } from './settings-frame';
import { changePasswordSchema, type ChangePasswordForm } from './settings-schemas';

function RowsSkeleton({ testID }: { testID: string }) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID={testID} accessibilityLabel={t('ui.loading')} style={{ gap: spacing.md }}>
      {Array.from({ length: 4 }, (_, index) => (
        <Skeleton key={index} shape="block" height={sizes.buttonHeightLg} />
      ))}
    </SkeletonGroup>
  );
}

/** Account info (SET-1): email, username and creation date, read-only. Names change in Edit profile. */
export function AccountInfoScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const format = useFormat();
  const { account, loading, error, refetch } = useOwnProfile();
  const { refreshing, onRefresh } = useRefresh(refetch);

  return (
    <SettingsScreenFrame
      id="settingsAccount"
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
    >
      <View style={{ paddingTop: spacing.md }}>
        <DataState
          data={account}
          loading={loading}
          error={error}
          onRetry={() => void refetch().catch(() => undefined)}
          skeleton={<RowsSkeleton testID="account-skeleton" />}
        >
          {(me) => {
            const rows: { key: string; icon: IconName; label: string; value: string }[] = [
              {
                key: 'name',
                icon: 'account-outline',
                label: t('settings.account.name'),
                value: `${me.firstName} ${me.lastName}`.trim(),
              },
              {
                key: 'username',
                icon: 'at',
                label: t('auth.fields.username'),
                value: me.username,
              },
              {
                key: 'email',
                icon: 'email-outline',
                label: t('auth.fields.email'),
                value: me.email,
              },
              {
                key: 'created',
                icon: 'calendar-account-outline',
                label: t('settings.account.created'),
                value: format.date(me.createdAt, 'long'),
              },
            ];
            return (
              <View style={{ gap: spacing.lg }}>
                <Card padding="none">
                  {rows.map((row, index) => (
                    <View key={row.key}>
                      {index > 0 ? <Divider inset="xxxl" /> : null}
                      <ListItem
                        testID={`account-${row.key}`}
                        icon={row.icon}
                        title={row.value}
                        subtitle={row.label}
                        trailing={
                          row.key === 'email' && me.emailVerified ? (
                            <Tag
                              tone="success"
                              icon="check-circle-outline"
                              label={t('settings.account.verified')}
                            />
                          ) : undefined
                        }
                      />
                    </View>
                  ))}
                </Card>
                <Text variant="body" color="textSecondary">
                  {t('settings.account.editHint')}
                </Text>
                <Button
                  testID="account-edit-profile"
                  label={t('shell.editProfile')}
                  icon="account-edit-outline"
                  variant="secondary"
                  fullWidth
                  onPress={() => router.push(routes.editProfile)}
                />
              </View>
            );
          }}
        </DataState>
      </View>
    </SettingsScreenFrame>
  );
}

/** Change password (BR-16.4, BR-16.10). The server ends the account's other sessions. */
export function ChangePasswordScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const auth = useAuth();
  const toast = useToast();
  const message = useErrorMessage();
  const { control, handleSubmit, setError, reset } = useForm<ChangePasswordForm>({
    resolver: zodResolver(changePasswordSchema),
    mode: 'onTouched',
    defaultValues: { currentPassword: '', newPassword: '', newPasswordConfirmation: '' },
  });
  const [busy, setBusy] = useState(false);
  const [banner, setBanner] = useState<string | null>(null);
  const singleFlight = useSingleFlight();

  const submit = handleSubmit((values) =>
    singleFlight(async () => {
      setBusy(true);
      setBanner(null);
      try {
        await auth.changePassword(values.currentPassword, values.newPassword);
        reset();
        toast.show({ message: t('settings.password.changed'), tone: 'success' });
        router.back();
      } catch (error) {
        if (normalizeError(error).code === 'INVALID_CREDENTIALS') {
          setError('currentPassword', {
            type: 'server',
            message: 'settings.password.currentWrong',
          });
        } else {
          const mapped = mapSubmitError(error, ['newPassword']);
          for (const [field, key] of Object.entries(mapped.fields)) {
            setError(field as 'newPassword', { type: 'server', message: key });
          }
          if (mapped.banner) setBanner(message(error));
        }
      } finally {
        setBusy(false);
      }
    }),
  );

  return (
    <SettingsScreenFrame id="settingsPassword" keyboardAvoiding>
      <View style={{ gap: spacing.lg, paddingTop: spacing.md }}>
        <Text variant="body" color="textSecondary">
          {t('settings.password.intro')}
        </Text>
        <FormField
          control={control}
          name="currentPassword"
          label={t('settings.password.current')}
          secure
          autoCapitalize="none"
          autoComplete="current-password"
          textContentType="password"
          returnKeyType="next"
        />
        <FormField
          control={control}
          name="newPassword"
          label={t('settings.password.new')}
          helper={t('settings.password.rules')}
          secure
          autoCapitalize="none"
          autoComplete="new-password"
          textContentType="newPassword"
          returnKeyType="next"
        />
        <FormField
          control={control}
          name="newPasswordConfirmation"
          label={t('settings.password.confirm')}
          secure
          autoCapitalize="none"
          autoComplete="new-password"
          textContentType="newPassword"
          returnKeyType="go"
          onSubmitEditing={() => void submit()}
        />
        <FormBanner message={banner} />
        <Button
          testID="password-submit"
          label={t('settings.password.submit')}
          size="lg"
          fullWidth
          loading={busy}
          onPress={() => void submit()}
        />
      </View>
    </SettingsScreenFrame>
  );
}

const consequenceKeys = ['profile', 'checkIns', 'social', 'irreversible'] as const;

/**
 * Delete account (SET-3, BR-16.11): a confirmation that spells out the consequences, then the
 * password. Only after the server confirmed does the app clear its tokens and cache and sign out.
 */
export function DeleteAccountScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const auth = useAuth();
  const message = useErrorMessage();
  const [confirming, setConfirming] = useState(false);
  const [askPassword, setAskPassword] = useState(false);
  const [password, setPassword] = useState('');
  const [passwordError, setPasswordError] = useState<string | undefined>();
  const [banner, setBanner] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const singleFlight = useSingleFlight();

  const deleteNow = () =>
    singleFlight(async () => {
      if (password.length === 0) {
        setPasswordError(t('auth.validation.required'));
        return;
      }
      setBusy(true);
      setBanner(null);
      setPasswordError(undefined);
      try {
        await auth.deleteAccount(password);
      } catch (error) {
        if (normalizeError(error).code === 'INVALID_CREDENTIALS') {
          setPasswordError(t('settings.delete.passwordWrong'));
        } else {
          setBanner(message(error));
        }
      } finally {
        setBusy(false);
      }
    });

  return (
    <SettingsScreenFrame id="settingsDeleteAccount" keyboardAvoiding>
      <View style={{ gap: spacing.lg, paddingTop: spacing.md }}>
        <Text variant="bodyLarge">{t('settings.delete.intro')}</Text>
        <Card style={{ gap: spacing.md }}>
          {consequenceKeys.map((key) => (
            <View key={key} style={{ flexDirection: 'row', gap: spacing.md }}>
              <Icon name="alert-circle-outline" size="md" color="danger" />
              <Text variant="body" style={{ flex: 1 }}>
                {t(`settings.delete.consequences.${key}`)}
              </Text>
            </View>
          ))}
        </Card>

        {askPassword ? (
          <View style={{ gap: spacing.lg }} testID="delete-password-step">
            <TextField
              testID="delete-password"
              label={t('settings.delete.passwordLabel')}
              helper={t('settings.delete.passwordHelper')}
              error={passwordError}
              value={password}
              onChangeText={(text) => {
                setPassword(text);
                setPasswordError(undefined);
              }}
              secure
              autoCapitalize="none"
              autoComplete="current-password"
              textContentType="password"
              returnKeyType="go"
              onSubmitEditing={() => void deleteNow()}
            />
            <FormBanner message={banner} />
            <Button
              testID="delete-final"
              label={t('settings.delete.final')}
              icon="delete-outline"
              variant="destructive"
              size="lg"
              fullWidth
              loading={busy}
              onPress={() => void deleteNow()}
            />
            <Button
              testID="delete-cancel"
              label={t('ui.cancel')}
              variant="ghost"
              disabled={busy}
              onPress={() => {
                setAskPassword(false);
                setPassword('');
                setPasswordError(undefined);
                setBanner(null);
              }}
            />
          </View>
        ) : (
          <Button
            testID="delete-start"
            label={t('settings.delete.start')}
            icon="delete-outline"
            variant="destructive"
            size="lg"
            fullWidth
            onPress={() => setConfirming(true)}
          />
        )}

        <Dialog
          testID="delete-dialog"
          visible={confirming}
          destructive
          title={t('settings.delete.dialogTitle')}
          message={t('settings.delete.dialogBody')}
          confirmLabel={t('settings.delete.dialogConfirm')}
          onCancel={() => setConfirming(false)}
          onConfirm={() => {
            setConfirming(false);
            setAskPassword(true);
          }}
        />
      </View>
    </SettingsScreenFrame>
  );
}

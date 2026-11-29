import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';

import { useSession } from '@/features/auth/session-store';
import { openAppSettings, usePermission } from '@/lib/permissions';
import { createAsyncPreferenceStore } from '@/lib/storage/preferences';
import { Notice } from '@/ui';

import { usePush } from './push-context';

const store = createAsyncPreferenceStore();

/** One flag per account: "Not now" is remembered on this device, so the card does not nag. */
const dismissKey = (userId: string | null) => `gezgin.pushOptIn.dismissed.${userId ?? 'anonymous'}`;

/**
 * The invitation to turn on push (PERM-2, PERM-4), shown at the top of the notification center
 * and nowhere else: the person opened it to hear about activity, so that is the moment to explain
 * why a push permission helps. It explains first; only its button shows the system dialog.
 * After a grant the token is registered at once. Refused: it says what is missing and offers to
 * try again; refused for good: it leads to the system settings. Nothing is drawn once the
 * permission is granted or the person chose "Not now".
 */
export function PushOptIn() {
  const { t } = useTranslation();
  const { userId } = useSession();
  const { push, permission, registration } = usePush();
  const { state, request, requesting } = usePermission(permission);
  const [dismissed, setDismissed] = useState<boolean | null>(null);

  useEffect(() => {
    let active = true;
    void store.get(dismissKey(userId)).then((value) => {
      if (active) setDismissed(value === 'true');
    });
    return () => {
      active = false;
    };
  }, [userId]);

  const allow = useCallback(async () => {
    // The Android channel must exist before the system dialog can appear (Android 13 and newer).
    await push.prepare().catch(() => undefined);
    const next = await request();
    if (next === 'granted') await registration.sync();
  }, [push, request, registration]);

  const notNow = useCallback(() => {
    setDismissed(true);
    void store.set(dismissKey(userId), 'true');
  }, [userId]);

  if (state === null || state === 'granted' || dismissed !== false) return null;

  const copy = state === 'undetermined' ? 'rationale' : state;
  return (
    <Notice
      testID="push-opt-in"
      tone="info"
      icon="bell-ring-outline"
      title={t('notifications.optIn.title')}
      body={t(`permissions.notifications.${copy}`)}
      actions={[
        state === 'blocked'
          ? { label: t('permissions.openSettings'), onPress: () => void openAppSettings() }
          : {
              label: state === 'denied' ? t('permissions.tryAgain') : t('permissions.allow'),
              onPress: () => void allow(),
              loading: requesting,
              testID: 'push-opt-in-allow',
            },
        { label: t('permissions.notNow'), onPress: notNow, variant: 'secondary' },
      ]}
    />
  );
}

import { Stack, useNavigation } from 'expo-router';
import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';

import { useStackScreenOptions } from '@/features/shell/stack-options';
import { useLeaveGuard } from '@/features/system/use-leave-guard';
import { Dialog, IconButton } from '@/ui';

import { useComposeStore } from './compose-store';

/** True while the open compose session holds something the user wrote or attached. */
export function hasUnsharedDraft(state: ReturnType<typeof useComposeStore.getState>): boolean {
  if (state.result || !state.session) return false;
  return state.session.caption.trim().length > 0 || state.session.photos.length > 0;
}

/**
 * The check-in flow (Nearby, Compose, Result) as its own stack inside a modal. The close
 * button dismisses the whole modal: `useNavigation()` here is the parent stack's navigation
 * for the `new-check-in` route, so `goBack()` pops the modal, not a step of the flow.
 *
 * The compose session (request id, caption, photos, result) lives exactly as long as the
 * flow: closing the modal drops it, so the next check-in starts clean with a new request id.
 * Closing with a caption or photos that were not shared first asks for confirmation (the close
 * button, the swipe-down gesture and the hardware back button all pass through the guard).
 * Going back one step inside the flow keeps the draft, so it never asks.
 */
export function CheckInFlowLayout() {
  const { t } = useTranslation();
  const navigation = useNavigation();
  const options = useStackScreenOptions();
  const dirty = useComposeStore(hasUnsharedDraft);
  const leaveGuard = useLeaveGuard(dirty);

  useEffect(() => () => useComposeStore.getState().reset(), []);

  return (
    <>
      <Stack
        screenOptions={{
          ...options,
          headerRight: () => (
            <IconButton
              testID="check-in-flow-close"
              icon="close"
              label={t('nav.close')}
              onPress={() => navigation.goBack()}
            />
          ),
        }}
      >
        {/* The check-in is saved: going back to the form would invite a duplicate. */}
        <Stack.Screen name="result" options={{ headerBackVisible: false, gestureEnabled: false }} />
      </Stack>
      <Dialog
        testID="check-in-flow-discard"
        visible={leaveGuard.confirmOpen}
        title={t('checkin.compose.leave.title')}
        message={t('checkin.compose.leave.body')}
        confirmLabel={t('checkin.compose.leave.discard')}
        cancelLabel={t('checkin.compose.leave.keep')}
        destructive
        onConfirm={leaveGuard.discard}
        onCancel={leaveGuard.stay}
      />
    </>
  );
}

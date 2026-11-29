import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useErrorMessage } from '@/lib/api';
import { Button, useToast, useTheme } from '@/ui';

import type { FollowKind } from './follow-cache';
import { useFollowActions } from './use-follow-actions';
import { userName } from './user-row';

/**
 * Accept and Reject for the request a person made to the viewer (BR-12.3), used on the requests
 * list and inline on the person's profile. Both answer with the follow payload, so the cache
 * (relationship, counts, the list, the badge) follows the server. A request that no longer
 * exists (`NOT_FOUND`) is reported through `onGone` so the caller can refresh its list.
 */
export function RequestActions({
  user,
  onDone,
  onGone,
  testID,
}: {
  user: { id: string; firstName: string; lastName: string };
  onDone?: (kind: 'accept' | 'reject') => void;
  onGone?: () => void;
  testID?: string;
}) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const { run, pending } = useFollowActions();
  const name = userName(user);

  const send = async (kind: Extract<FollowKind, 'accept' | 'reject'>) => {
    const result = await run(kind, user.id);
    if (result.ok) {
      if (kind === 'accept') {
        toast.show({ message: t('social.requests.accepted', { name }), tone: 'success' });
      }
      onDone?.(kind);
    } else if (!result.skipped) {
      toast.show({ message: errorMessage(result.error), tone: 'error' });
      if (result.code === 'NOT_FOUND') onGone?.();
    }
  };

  return (
    <View testID={testID} style={{ flexDirection: 'row', gap: spacing.md }}>
      <Button
        testID={testID ? `${testID}-accept` : undefined}
        style={{ flex: 1 }}
        size="md"
        label={t('social.requests.accept')}
        icon="check"
        loading={pending === 'accept'}
        disabled={pending === 'reject'}
        accessibilityHint={t('social.requests.acceptHint', { name })}
        onPress={() => void send('accept')}
      />
      <Button
        testID={testID ? `${testID}-reject` : undefined}
        style={{ flex: 1 }}
        size="md"
        variant="secondary"
        label={t('social.requests.reject')}
        loading={pending === 'reject'}
        disabled={pending === 'accept'}
        accessibilityHint={t('social.requests.rejectHint', { name })}
        onPress={() => void send('reject')}
      />
    </View>
  );
}

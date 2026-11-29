import { useState } from 'react';
import { useTranslation } from 'react-i18next';

import type { ViewerRelationship } from '@/graphql/graphql';
import { useErrorMessage } from '@/lib/api';
import { Button, Dialog, useToast, type ButtonProps } from '@/ui';

import type { FollowKind } from './follow-cache';
import { useFollowActions } from './use-follow-actions';
import { userName } from './user-row';

/** What the button needs of a person; all of it comes from the server (API_CONTRACT 7). */
export type FollowButtonUser = {
  id: string;
  firstName: string;
  lastName: string;
  viewerRelationship: ViewerRelationship;
  followsViewer: boolean;
};

export type FollowButtonProps = {
  user: FollowButtonUser;
  size?: ButtonProps['size'];
  fullWidth?: boolean;
  testID?: string;
};

type Confirming = 'unfollow' | 'cancelRequest' | null;

/**
 * The follow button of a profile or a list row (FLW-1 to FLW-5). Its state is the server's
 * `viewerRelationship`: `NONE` offers Follow (Follow back when the person follows the viewer),
 * `FOLLOWING` shows Following and asks before unfollowing, `REQUESTED` shows Request sent and
 * asks before cancelling, `SELF` draws nothing. A press sends the operation; the new state
 * arrives with the answer and is never guessed. While it runs the button shows busy.
 */
export function FollowButton({ user, size = 'md', fullWidth, testID }: FollowButtonProps) {
  const { t } = useTranslation();
  const toast = useToast();
  const errorMessage = useErrorMessage();
  const { run, pending } = useFollowActions();
  const [confirming, setConfirming] = useState<Confirming>(null);
  const name = userName(user);

  const send = async (kind: FollowKind) => {
    const result = await run(kind, user.id);
    if (!result.ok && !result.skipped) {
      toast.show({ message: errorMessage(result.error), tone: 'error' });
    }
  };

  if (user.viewerRelationship === 'SELF') return null;

  const confirm = async () => {
    const kind = confirming;
    setConfirming(null);
    if (kind) await send(kind);
  };

  const busy = pending !== null;
  const common = { size, fullWidth, loading: busy, testID };

  let button;
  if (user.viewerRelationship === 'FOLLOWING') {
    button = (
      <Button
        {...common}
        label={t('social.follow.following')}
        icon="check"
        variant="secondary"
        accessibilityHint={t('social.follow.followingHint', { name })}
        onPress={() => setConfirming('unfollow')}
      />
    );
  } else if (user.viewerRelationship === 'REQUESTED') {
    button = (
      <Button
        {...common}
        label={t('social.follow.requested')}
        icon="clock-outline"
        variant="secondary"
        accessibilityHint={t('social.follow.requestedHint', { name })}
        onPress={() => setConfirming('cancelRequest')}
      />
    );
  } else {
    button = (
      <Button
        {...common}
        label={user.followsViewer ? t('social.follow.followBack') : t('social.follow.follow')}
        icon="account-plus-outline"
        accessibilityHint={t('social.follow.followHint', { name })}
        onPress={() => void send('follow')}
      />
    );
  }

  return (
    <>
      {button}
      {confirming === 'unfollow' ? (
        <Dialog
          visible
          testID={testID ? `${testID}-confirm` : undefined}
          title={t('social.follow.unfollowTitle', { name })}
          message={t('social.follow.unfollowBody')}
          confirmLabel={t('social.follow.unfollowConfirm')}
          cancelLabel={t('social.follow.keep')}
          destructive
          onConfirm={() => void confirm()}
          onCancel={() => setConfirming(null)}
        />
      ) : null}
      {confirming === 'cancelRequest' ? (
        <Dialog
          visible
          testID={testID ? `${testID}-confirm` : undefined}
          title={t('social.follow.cancelTitle')}
          message={t('social.follow.cancelBody', { name })}
          confirmLabel={t('social.follow.cancelConfirm')}
          cancelLabel={t('social.follow.keep')}
          destructive
          onConfirm={() => void confirm()}
          onCancel={() => setConfirming(null)}
        />
      ) : null}
    </>
  );
}

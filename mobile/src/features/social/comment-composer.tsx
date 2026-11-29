import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { ApiErrorState } from '@/features/system/api-error-state';
import { normalizeError, useErrorMessage } from '@/lib/api';
import { useCountdown } from '@/lib/use-countdown';
import { Button, Notice, Skeleton, SkeletonGroup, TextArea, useTheme } from '@/ui';

import { PendingCommentRow } from './comment-row';
import { useAddComment, useCommentRules } from './use-comments';

/** The localized line for a rejected comment text, from the server's field and rule. */
function bodyRuleKey(error: unknown): string | null {
  const { code, details } = normalizeError(error);
  if (code !== 'VALIDATION_FAILED' || !Array.isArray(details.fields)) return null;
  for (const entry of details.fields as unknown[]) {
    if (!entry || typeof entry !== 'object') continue;
    const { field, rule } = entry as { field?: unknown; rule?: unknown };
    if (field !== 'body') continue;
    if (rule === 'Duplicate') return 'social.comments.errors.duplicate';
    if (rule === 'NotBlank') return 'social.comments.errors.blank';
    if (rule === 'Size') return 'social.comments.errors.tooLong';
  }
  return null;
}

export type CommentComposerProps = {
  checkInId: string;
  /** The check-in disappeared while the viewer was writing (`NOT_FOUND`). */
  onCheckInGone: () => void;
  /** A comment was accepted. `shown` is false when it joins a list that has older pages to load. */
  onPosted: (shown: boolean) => void;
};

/**
 * The comment composer (CMT-1, CMT-3, CMT-4). The limit and its live counter come from
 * `commentRules.maxLength`; the app has no copy of it, so the field waits for the answer. While a
 * comment is on its way it shows as a dimmed pending row and the field is clear; when the server
 * refuses it, the text comes back with a localized reason: the rejected text (`NotBlank`, `Size`,
 * `Duplicate`), a wait that counts down (`RATE_LIMITED`), or a notice. Nothing the viewer wrote
 * is ever lost to a failure.
 */
export function CommentComposer({ checkInId, onCheckInGone, onPosted }: CommentComposerProps) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const errorMessage = useErrorMessage();
  const rules = useCommentRules();
  const { send, sending } = useAddComment(checkInId);
  const [text, setText] = useState('');
  const [pending, setPending] = useState<string | null>(null);
  const [failure, setFailure] = useState<{ error: unknown; at: number } | null>(null);

  const retryAfter = failure ? normalizeError(failure.error).details.retryAfterSeconds : undefined;
  const wait = useCountdown(typeof retryAfter === 'number' ? retryAfter : null, failure?.at);
  const body = text.trim();
  const ruleKey = failure ? bodyRuleKey(failure.error) : null;
  const code = failure ? normalizeError(failure.error).code : null;

  const submit = async () => {
    if (sending || body.length === 0 || wait > 0) return;
    setFailure(null);
    setPending(body);
    setText('');
    try {
      const { shown } = await send(body);
      setPending(null);
      onPosted(shown);
    } catch (error) {
      setPending(null);
      setText(body);
      setFailure({ error: error ?? new Error('addComment failed'), at: Date.now() });
      if (normalizeError(error).code === 'NOT_FOUND') onCheckInGone();
    }
  };

  if (rules.error) {
    return (
      <ApiErrorState
        testID="comment-rules-error"
        error={rules.error}
        retrying={rules.loading}
        onRetry={() => void rules.refetch().catch(() => undefined)}
      />
    );
  }
  if (rules.maxLength === undefined) {
    return (
      <SkeletonGroup
        testID="comment-composer-skeleton"
        accessibilityLabel={t('social.comments.loading')}
      >
        <Skeleton shape="block" />
      </SkeletonGroup>
    );
  }

  const fieldError = ruleKey
    ? t(ruleKey)
    : code === 'RATE_LIMITED' && failure && (wait > 0 || typeof retryAfter !== 'number')
      ? errorMessage(failure.error)
      : undefined;
  const showNotice =
    failure !== null &&
    !fieldError &&
    code !== 'NOT_FOUND' &&
    code !== 'VALIDATION_FAILED' &&
    code !== 'RATE_LIMITED';
  const showValidation = failure !== null && !fieldError && code === 'VALIDATION_FAILED';

  return (
    <View style={{ gap: spacing.md }}>
      {pending ? <PendingCommentRow testID="comment-pending" body={pending} /> : null}
      <TextArea
        testID="comment-input"
        label={t('social.comments.inputLabel')}
        placeholder={t('social.comments.placeholder')}
        value={text}
        onChangeText={(next) => {
          setText(next);
          if (failure && code !== 'RATE_LIMITED') setFailure(null);
        }}
        limit={rules.maxLength}
        minLines={2}
        error={fieldError}
        autoCapitalize="sentences"
      />
      {code === 'NOT_FOUND' ? (
        <Notice
          testID="comment-gone"
          tone="danger"
          title={t('social.comments.gone.title')}
          body={t('social.comments.gone.body')}
        />
      ) : null}
      {showNotice || showValidation ? (
        <Notice
          testID="comment-error"
          tone="danger"
          title={t('social.comments.failedTitle')}
          body={errorMessage(failure?.error)}
        />
      ) : null}
      <Button
        testID="comment-send"
        label={
          wait > 0 ? t('social.comments.postWait', { seconds: wait }) : t('social.comments.post')
        }
        icon="send-outline"
        loading={sending}
        disabled={sending || body.length === 0 || wait > 0 || code === 'NOT_FOUND'}
        onPress={() => void submit()}
      />
    </View>
  );
}

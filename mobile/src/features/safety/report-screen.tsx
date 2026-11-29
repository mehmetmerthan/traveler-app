import { Stack, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import type { ReportReason } from '@/graphql/graphql';
import { normalizeError, useErrorMessage } from '@/lib/api';
import {
  Button,
  EmptyState,
  IconButton,
  Notice,
  Radio,
  Screen,
  Text,
  TextArea,
  useTheme,
} from '@/ui';

import { closeModal } from './modal-navigation';
import {
  isOwnContentError,
  parseReportTarget,
  reportNoteMaxLength,
  reportReasons,
  type ReportTarget,
} from './report-model';
import { useReport } from './use-report';

type Outcome =
  { kind: 'sent'; already: boolean } | { kind: 'gone' } | { kind: 'failed'; error: unknown };

/**
 * Report dialog (MOD-1, BR-20.1), one screen for a user, a check-in, a comment and a photo,
 * presented as a modal route at `/report?targetType=&targetId=`. A reason is required, a note of
 * up to 500 characters is optional. The server keeps one open report per person and target, so
 * sending again is safe; `alreadyReported` is a success with its own wording, never an error.
 * `NOT_FOUND` (it is gone, or no longer visible) and `OwnContent` have their own lines, and the
 * choice stays on screen after any failure so nothing has to be typed twice.
 */
export function ReportScreen() {
  const { t } = useTranslation();
  const params = useLocalSearchParams<{ targetType?: string; targetId?: string }>();
  const target = parseReportTarget(params.targetType, params.targetId);

  return (
    <>
      <Stack.Screen
        options={{
          title: t('screens.report.title'),
          headerRight: () => (
            <IconButton icon="close" label={t('nav.close')} onPress={closeModal} />
          ),
        }}
      />
      <Screen testID="screen-report" edges={['bottom']} keyboardAvoiding>
        {target ? (
          <ReportForm target={target} />
        ) : (
          <EmptyState
            testID="report-invalid"
            tone="neutral"
            icon="flag-off-outline"
            title={t('safety.report.invalidTitle')}
            body={t('safety.report.invalidBody')}
            action={{ label: t('safety.report.done'), variant: 'secondary', onPress: closeModal }}
          />
        )}
      </Screen>
    </>
  );
}

function ReportForm({ target }: { target: ReportTarget }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const errorMessage = useErrorMessage();
  const { send, sending } = useReport();
  const [reason, setReason] = useState<ReportReason | null>(null);
  const [note, setNote] = useState('');
  const [outcome, setOutcome] = useState<Outcome | null>(null);

  if (outcome?.kind === 'sent') {
    return (
      <EmptyState
        testID={outcome.already ? 'report-already' : 'report-sent'}
        icon={outcome.already ? 'flag-checkered' : 'check-circle-outline'}
        tone="primary"
        title={t(outcome.already ? 'safety.report.alreadyTitle' : 'safety.report.successTitle')}
        body={t(outcome.already ? 'safety.report.alreadyBody' : 'safety.report.successBody')}
        action={{ label: t('safety.report.done'), onPress: closeModal }}
      />
    );
  }
  if (outcome?.kind === 'gone') {
    return (
      <EmptyState
        testID="report-gone"
        tone="neutral"
        icon="flag-off-outline"
        title={t('safety.report.goneTitle')}
        body={t('safety.report.goneBody')}
        action={{ label: t('safety.report.done'), variant: 'secondary', onPress: closeModal }}
      />
    );
  }

  const submit = async () => {
    if (!reason) return;
    const result = await send(target, reason, note);
    if (result.ok) setOutcome({ kind: 'sent', already: result.already });
    else if (result.skipped) return;
    else if (result.code === 'NOT_FOUND') setOutcome({ kind: 'gone' });
    else setOutcome({ kind: 'failed', error: result.error });
  };

  const failure = outcome?.kind === 'failed' ? outcome.error : null;
  const failureMessage = failure
    ? isOwnContentError(normalizeError(failure).details)
      ? t('safety.report.ownContent')
      : errorMessage(failure)
    : null;

  return (
    <View style={{ gap: spacing.lg, paddingTop: spacing.md }}>
      <Text variant="body" color="textSecondary" testID="report-intro">
        {t(`safety.report.intro.${target.type}`)}
      </Text>
      <View accessibilityRole="radiogroup" style={{ gap: spacing.xxs }}>
        <Text variant="title3" accessibilityRole="header">
          {t('safety.report.reasonLabel')}
        </Text>
        {reportReasons.map((option) => (
          <Radio
            key={option}
            testID={`report-reason-${option}`}
            label={t(`safety.report.reasons.${option}`)}
            selected={reason === option}
            disabled={sending}
            onSelect={() => setReason(option)}
          />
        ))}
      </View>
      <TextArea
        testID="report-note"
        label={t('safety.report.noteLabel')}
        placeholder={t('safety.report.notePlaceholder')}
        value={note}
        onChangeText={setNote}
        limit={reportNoteMaxLength}
        maxLength={reportNoteMaxLength}
        disabled={sending}
      />
      {failureMessage ? (
        <Notice
          testID="report-error"
          tone="danger"
          title={t('safety.report.failedTitle')}
          body={failureMessage}
        />
      ) : null}
      <Button
        testID="report-submit"
        label={t('safety.report.submit')}
        icon="flag-outline"
        size="lg"
        fullWidth
        loading={sending}
        disabled={!reason}
        onPress={() => void submit()}
      />
    </View>
  );
}

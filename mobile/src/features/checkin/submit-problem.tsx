import { useTranslation } from 'react-i18next';

import { useErrorMessage } from '@/lib/api';
import { useCountdown } from '@/lib/use-countdown';
import { Notice, type IconName, type NoticeAction, type NoticeTone } from '@/ui';

import { LocationNotice } from './location-notice';
import type { SubmitProblem } from './use-submit-check-in';

export type SubmitProblemNoticeProps = {
  problem: SubmitProblem;
  /** Sends the same check-in again (same `clientRequestId`, a fresh position). */
  onRetry: () => void;
  retrying: boolean;
  /** Goes back to the nearby list. */
  onChoosePlace: () => void;
};

function waitSeconds(details: Readonly<Record<string, unknown>>): number | null {
  const value = details.retryAfterSeconds;
  return typeof value === 'number' && Number.isFinite(value) && value > 0 ? value : null;
}

type Spec = { tone: NoticeTone; icon: IconName };

const specs: Record<string, Spec> = {
  TOO_FAR_FROM_PLACE: { tone: 'warning', icon: 'map-marker-distance' },
  LOCATION_INACCURATE: { tone: 'warning', icon: 'crosshairs-gps' },
  LOCATION_REQUIRED: { tone: 'warning', icon: 'crosshairs-question' },
  PLACE_NOT_FOUND: { tone: 'danger', icon: 'map-marker-off-outline' },
  RATE_LIMITED: { tone: 'warning', icon: 'timer-sand' },
  NETWORK_ERROR: { tone: 'info', icon: 'wifi-off' },
  VALIDATION_FAILED: { tone: 'danger', icon: 'alert-circle-outline' },
};

/**
 * What stopped the check-in, designed per cause: too far (with the distance and the allowed
 * distance the server reported), inaccurate or missing location, place gone, rate limit with a
 * countdown, no connection, validation. The form stays on screen, so nothing typed is lost.
 */
export function SubmitProblemNotice({
  problem,
  onRetry,
  retrying,
  onChoosePlace,
}: SubmitProblemNoticeProps) {
  const { t } = useTranslation();
  const message = useErrorMessage();
  const error = problem.kind === 'error' ? problem.error : null;
  const left = useCountdown(
    error?.code === 'RATE_LIMITED' ? waitSeconds(error.details) : null,
    error,
  );

  if (problem.kind === 'location') {
    return (
      <LocationNotice
        testID="submit-problem"
        reason={problem.reason}
        onRetry={onRetry}
        retrying={retrying}
      />
    );
  }

  const known = specs[problem.error.code];
  const code = problem.error.code;
  const checkAgain: NoticeAction = {
    label: t('checkin.problems.checkAgain'),
    onPress: onRetry,
    loading: retrying,
    testID: 'submit-retry',
  };
  const choosePlace: NoticeAction = {
    label: t('checkin.problems.chooseAnotherPlace'),
    onPress: onChoosePlace,
    variant: 'secondary',
    testID: 'submit-choose-place',
  };
  const tryAgain: NoticeAction = {
    label:
      left > 0
        ? t('checkin.problems.tryAgainIn', { seconds: left })
        : t('checkin.problems.tryAgain'),
    onPress: onRetry,
    loading: retrying,
    disabled: left > 0,
    testID: 'submit-retry',
  };

  let actions: NoticeAction[];
  switch (code) {
    case 'TOO_FAR_FROM_PLACE':
      actions = [checkAgain, choosePlace];
      break;
    case 'LOCATION_INACCURATE':
    case 'LOCATION_REQUIRED':
      actions = [checkAgain];
      break;
    case 'PLACE_NOT_FOUND':
      actions = [{ ...choosePlace, variant: 'primary' }];
      break;
    case 'VALIDATION_FAILED':
      actions = [];
      break;
    case 'RATE_LIMITED':
    case 'NETWORK_ERROR':
      actions = [tryAgain];
      break;
    default:
      actions = problem.error.retryable ? [tryAgain] : [];
  }

  const title = known ? t(`checkin.problems.${code}`) : t('checkin.problems.other');
  const body =
    code === 'NETWORK_ERROR'
      ? `${message(problem.error)} ${t('checkin.problems.kept')}`
      : message(problem.error);

  return (
    <Notice
      testID="submit-problem"
      tone={known?.tone ?? 'danger'}
      icon={known?.icon}
      title={title}
      body={body}
      actions={actions}
    />
  );
}

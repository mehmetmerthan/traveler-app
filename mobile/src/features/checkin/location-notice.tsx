import { useTranslation } from 'react-i18next';

import type { LocationFailure } from '@/lib/location';
import { openAppSettings } from '@/lib/permissions';
import { Notice, type NoticeAction } from '@/ui';

export type LocationNoticeProps = {
  reason: LocationFailure;
  /** Reads the position again (or, for `permission`, asks for access again). */
  onRetry: () => void;
  retrying?: boolean;
  testID?: string;
};

/**
 * Why the position could not be read, and what the user can do about it. Switched-off services
 * and refused access both end in the system settings; a timeout and other failures just retry.
 */
export function LocationNotice({ reason, onRetry, retrying, testID }: LocationNoticeProps) {
  const { t } = useTranslation();
  const settings: NoticeAction = {
    label: t('checkin.problems.openSettings'),
    onPress: () => void openAppSettings(),
    variant: reason === 'permission' || reason === 'services-disabled' ? 'primary' : 'secondary',
  };
  const retry: NoticeAction = {
    label:
      reason === 'permission'
        ? t('checkin.problems.allowLocation')
        : t('checkin.problems.tryAgain'),
    onPress: onRetry,
    loading: retrying,
    variant: reason === 'permission' || reason === 'services-disabled' ? 'secondary' : 'primary',
  };
  const actions =
    reason === 'permission' || reason === 'services-disabled'
      ? [settings, retry]
      : [retry, settings];

  return (
    <Notice
      testID={testID}
      tone="warning"
      icon={reason === 'services-disabled' ? 'crosshairs-off' : 'crosshairs-gps'}
      title={t(`checkin.location.${reason}.title`)}
      body={t(`checkin.location.${reason}.body`)}
      actions={actions}
    />
  );
}

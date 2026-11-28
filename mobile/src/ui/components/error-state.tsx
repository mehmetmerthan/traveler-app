import type { StyleProp, ViewStyle } from 'react-native';
import { useTranslation } from 'react-i18next';

import { EmptyState } from './empty-state';

export type ErrorStateProps = {
  /** Defaults to the localized "Something went wrong". */
  title?: string;
  /** A localized message for the failure; defaults to a generic connection hint. */
  message?: string;
  /** Present on every data screen: retrying must be safe. */
  onRetry?: () => void;
  /** True while a retry is in flight: the button shows its busy state. */
  retrying?: boolean;
  /** Offline failures use the offline glyph and a neutral tone. */
  offline?: boolean;
  testID?: string;
  style?: StyleProp<ViewStyle>;
};

/** Error panel with a retry action. Announced to assistive technology when it appears. */
export function ErrorState({
  title,
  message,
  onRetry,
  retrying = false,
  offline = false,
  testID,
  style,
}: ErrorStateProps) {
  const { t } = useTranslation();
  return (
    <EmptyState
      testID={testID}
      style={style}
      tone={offline ? 'neutral' : 'danger'}
      icon={offline ? 'wifi-off' : 'alert-circle-outline'}
      title={title ?? t(offline ? 'ui.offline.title' : 'ui.error.title')}
      body={message ?? t(offline ? 'ui.offline.body' : 'ui.error.body')}
      action={
        onRetry
          ? { label: t('ui.retry'), onPress: onRetry, loading: retrying, variant: 'secondary' }
          : undefined
      }
    />
  );
}

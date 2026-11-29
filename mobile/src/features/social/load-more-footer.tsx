import { useTranslation } from 'react-i18next';

import { useErrorMessage } from '@/lib/api';
import { Button, Notice } from '@/ui';

export type LoadMoreFooterProps = {
  /** Nothing is drawn when there is no further page. */
  hasNextPage: boolean;
  loadingMore: boolean;
  moreError: unknown;
  onLoadMore: () => void;
  /** "Show more" and the title of the failure notice, already localized. */
  moreLabel: string;
  errorTitle: string;
  /** What shows while the next page loads (a skeleton shaped like the rows). */
  loading: React.ReactNode;
  testID: string;
};

/** Under a paged list: the next page loading, its retry notice, or the "Show more" button. */
export function LoadMoreFooter({
  hasNextPage,
  loadingMore,
  moreError,
  onLoadMore,
  moreLabel,
  errorTitle,
  loading,
  testID,
}: LoadMoreFooterProps) {
  const { t } = useTranslation();
  const errorMessage = useErrorMessage();
  if (!hasNextPage) return null;
  if (moreError) {
    return (
      <Notice
        testID={`${testID}-error`}
        tone="danger"
        title={errorTitle}
        body={errorMessage(moreError)}
        actions={[{ label: t('ui.retry'), onPress: onLoadMore }]}
      />
    );
  }
  if (loadingMore) return <>{loading}</>;
  return <Button testID={testID} label={moreLabel} variant="secondary" onPress={onLoadMore} />;
}

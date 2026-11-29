import { router } from 'expo-router';
import { useTranslation } from 'react-i18next';

import { useErrorMessage } from '@/lib/api';
import { routes } from '@/lib/routes';
import { Button, EmptyState, Notice } from '@/ui';

import { CheckInCardsSkeleton } from './check-in-card';
import type { UserCheckIns } from './use-user-check-ins';

/**
 * What a journal list shows when it has no cards: a skeleton while the first page loads, an
 * error panel with a retry, or the designed empty state. `own` adds the way forward (discover
 * places) that only makes sense on the viewer's own journal.
 */
export function JournalEmpty({
  journal,
  own = false,
  onRetry,
  testID = 'journal',
}: {
  journal: UserCheckIns;
  own?: boolean;
  onRetry: () => void;
  testID?: string;
}) {
  const { t } = useTranslation();
  const errorMessage = useErrorMessage();

  if (journal.error) {
    return (
      <Notice
        testID={`${testID}-error`}
        tone="danger"
        title={t('checkin.journal.errorTitle')}
        body={errorMessage(journal.error)}
        actions={[
          { label: t('ui.retry'), onPress: onRetry, variant: 'primary', loading: journal.loading },
        ]}
      />
    );
  }
  if (!journal.loaded) {
    return (
      <CheckInCardsSkeleton
        testID={`${testID}-skeleton`}
        label={t('checkin.journal.loading')}
        count={2}
      />
    );
  }
  return (
    <EmptyState
      testID={`${testID}-empty`}
      icon="map-marker-check-outline"
      title={t('checkin.journal.emptyTitle')}
      body={t('checkin.journal.emptyBody')}
      action={
        own
          ? {
              label: t('shell.discoverPlaces'),
              icon: 'compass-outline',
              onPress: () => router.push(routes.explore),
            }
          : undefined
      }
    />
  );
}

/** Under the loaded cards: the next page loading, its retry, or the "Show more" button. */
export function JournalFooter({
  journal,
  testID = 'journal',
}: {
  journal: UserCheckIns;
  testID?: string;
}) {
  const { t } = useTranslation();
  const errorMessage = useErrorMessage();
  if (journal.items.length === 0 || !journal.hasNextPage) return null;

  if (journal.moreError) {
    return (
      <Notice
        testID={`${testID}-more-error`}
        tone="danger"
        title={t('checkin.journal.moreErrorTitle')}
        body={errorMessage(journal.moreError)}
        actions={[{ label: t('ui.retry'), onPress: () => void journal.loadMore() }]}
      />
    );
  }
  if (journal.loadingMore) {
    return (
      <CheckInCardsSkeleton
        testID={`${testID}-more-loading`}
        label={t('checkin.journal.loading')}
        count={1}
      />
    );
  }
  return (
    <Button
      testID={`${testID}-more`}
      label={t('checkin.journal.more')}
      variant="secondary"
      onPress={() => void journal.loadMore()}
    />
  );
}

import { Stack } from 'expo-router';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { LoadMoreFooter } from '@/features/social/load-more-footer';
import { ApiErrorState } from '@/features/system/api-error-state';
import { useRefresh } from '@/features/system/data-state';
import { useOnReconnect } from '@/lib/connectivity';
import { EmptyState, Screen, Tabs, ThemedRefreshControl, useTheme, type IconName } from '@/ui';

import { ChallengeCard, ChallengeCardsSkeleton, type ChallengeSectionKey } from './challenge-card';
import { useChallengeCelebrations } from './use-challenge-celebrations';
import { useChallenges } from './use-challenges';

type ChallengeTab = 'active' | 'completed' | 'past';

const sections: Record<ChallengeTab, ChallengeSectionKey> = {
  active: 'ACTIVE',
  completed: 'COMPLETED',
  past: 'PAST',
};

const emptyIcons: Record<ChallengeTab, IconName> = {
  active: 'flag-checkered',
  completed: 'trophy-outline',
  past: 'history',
};

/** One section as a paginated list with its own loading, empty, error and offline states. */
function ChallengeList({ tab }: { tab: ChallengeTab }) {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const section = sections[tab];
  const challenges = useChallenges(section);
  const { refetch } = challenges;
  const refetchAll = useCallback(() => refetch(), [refetch]);
  const { refreshing, onRefresh } = useRefresh(refetchAll);
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  useOnReconnect(() => {
    if (!challenges.loaded) void refetch().catch(() => undefined);
  });
  const loadingLabel = t('challenges.loading');

  const empty = (() => {
    if (challenges.error) {
      return (
        <ApiErrorState
          testID="challenges-error"
          error={challenges.error}
          retrying={challenges.loading}
          onRetry={() => void refetch().catch(() => undefined)}
        />
      );
    }
    if (!challenges.loaded) {
      return <ChallengeCardsSkeleton testID="challenges-skeleton" label={loadingLabel} />;
    }
    return (
      <EmptyState
        testID={`challenges-empty-${tab}`}
        tone="primary"
        icon={emptyIcons[tab]}
        title={t(`challenges.empty.${tab}.title`)}
        body={t(`challenges.empty.${tab}.body`)}
      />
    );
  })();

  return (
    <FlatList
      testID={`challenges-list-${tab}`}
      data={challenges.items}
      keyExtractor={(item) => item.id}
      refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      onEndReached={() => void challenges.loadMore()}
      onEndReachedThreshold={0.5}
      contentContainerStyle={{
        gap: spacing.md,
        paddingTop: spacing.lg,
        paddingBottom: spacing.xl,
        flexGrow: 1,
      }}
      renderItem={({ item }) => <ChallengeCard item={item} section={section} />}
      ListEmptyComponent={<View style={{ flex: 1, justifyContent: 'center' }}>{empty}</View>}
      ListFooterComponent={
        <LoadMoreFooter
          testID="challenges-more"
          hasNextPage={challenges.hasNextPage && challenges.items.length > 0}
          loadingMore={challenges.loadingMore}
          moreError={challenges.moreError}
          onLoadMore={() => void challenges.loadMore()}
          moreLabel={t('challenges.more')}
          errorTitle={t('challenges.moreErrorTitle')}
          loading={
            <ChallengeCardsSkeleton
              testID="challenges-more-loading"
              label={loadingLabel}
              count={1}
            />
          }
        />
      }
    />
  );
}

/**
 * Challenges (NAV-4, PRD 20): Active, Completed and Past as in-screen tabs, each a cursor-paged
 * list of the viewer's own challenges. Opening the screen also celebrates completions that
 * arrived outside the check-in flow, once each (D-079).
 */
export function ChallengesScreen() {
  const { t } = useTranslation();
  const { spacing } = useTheme();
  const [tab, setTab] = useState<ChallengeTab>('active');
  // The completed section is read on every tab, so a completion is noticed wherever the viewer is.
  const completed = useChallenges('COMPLETED');
  useChallengeCelebrations(completed.items);
  const { refetch: refetchCompleted } = completed;
  useRefetchOnRefocus(() => void refetchCompleted().catch(() => undefined));

  return (
    <>
      <Stack.Screen options={{ title: t('screens.challenges.title') }} />
      <Screen edges={['bottom']} scroll={false} testID="screen-challenges">
        <Tabs
          testID="challenges-tabs"
          items={[
            { key: 'active', label: t('challenges.active') },
            { key: 'completed', label: t('challenges.completed') },
            { key: 'past', label: t('challenges.past') },
          ]}
          value={tab}
          onChange={setTab}
        />
        <View style={{ flex: 1, paddingTop: spacing.xs }}>
          <ChallengeList key={tab} tab={tab} />
        </View>
      </Screen>
    </>
  );
}

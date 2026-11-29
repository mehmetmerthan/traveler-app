import { useQuery } from '@apollo/client/react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { SectionEmpty } from '@/features/profile/overview-section';
import { useErrorMessage } from '@/lib/api';
import { Notice, Skeleton, SkeletonGroup, StatTile, useTheme } from '@/ui';

import { UserStatisticsDocument } from './statistics-operations';

/**
 * Body of the Overview statistics section (PRF-3): the four headline figures from
 * `userStatistics`. The server answers null when the content is hidden from the viewer; that is
 * a quiet private line, never a guess from the profile flags.
 */
export function OverviewStatistics({ userId }: { userId: string }) {
  const { t } = useTranslation();
  const { spacing, sizes } = useTheme();
  const errorMessage = useErrorMessage();
  const query = useQuery(UserStatisticsDocument, {
    variables: { userId },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const { refetch } = query;
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));

  if (query.data === undefined) {
    if (query.error) {
      return (
        <Notice
          testID="profile-stats-error"
          tone="danger"
          title={t('statistics.loadErrorTitle')}
          body={errorMessage(query.error)}
          actions={[
            {
              label: t('ui.retry'),
              variant: 'primary',
              loading: query.loading,
              onPress: () => void refetch().catch(() => undefined),
            },
          ]}
        />
      );
    }
    return (
      <SkeletonGroup
        testID="profile-stats-skeleton"
        style={{ flexDirection: 'row', gap: spacing.md }}
      >
        <Skeleton shape="block" height={sizes.avatarLg} style={{ flex: 1 }} />
        <Skeleton shape="block" height={sizes.avatarLg} style={{ flex: 1 }} />
      </SkeletonGroup>
    );
  }
  const stats = query.data.userStatistics;
  if (!stats) {
    return <SectionEmpty testID="profile-stats-private" text={t('statistics.privateOverview')} />;
  }
  const tiles = [
    ['checkIns', stats.totalCheckIns],
    ['places', stats.uniquePlaces],
    ['cities', stats.citiesVisited],
    ['countries', stats.countriesVisited],
  ] as const;
  return (
    <View
      testID="profile-stats"
      style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.md }}
    >
      {tiles.map(([key, value]) => (
        <StatTile
          key={key}
          testID={`profile-stat-${key}`}
          style={{ flexGrow: 1, flexBasis: '45%' }}
          value={value}
          label={t(`statistics.figures.${key}`)}
        />
      ))}
    </View>
  );
}

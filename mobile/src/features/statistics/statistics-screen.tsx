import { useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { DataState, useRefresh } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  Card,
  EmptyState,
  Icon,
  ListItem,
  ProgressBar,
  Screen,
  Skeleton,
  SkeletonGroup,
  StatTile,
  Text,
  ThemedRefreshControl,
  categoryIcon,
  useTheme,
  type IconName,
} from '@/ui';

import { ProvinceGrid } from './province-grid';
import { UserStatisticsDocument } from './statistics-operations';

function StatisticsSkeleton() {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID="statistics-skeleton" style={{ gap: spacing.lg }}>
      <View style={{ flexDirection: 'row', gap: spacing.md }}>
        <Skeleton shape="block" height={sizes.avatarLg} style={{ flex: 1 }} />
        <Skeleton shape="block" height={sizes.avatarLg} style={{ flex: 1 }} />
      </View>
      <View style={{ flexDirection: 'row', gap: spacing.md }}>
        <Skeleton shape="block" height={sizes.avatarLg} style={{ flex: 1 }} />
        <Skeleton shape="block" height={sizes.avatarLg} style={{ flex: 1 }} />
      </View>
      <Skeleton shape="block" height={sizes.avatarXl} />
    </SkeletonGroup>
  );
}

function Group({
  title,
  icon,
  children,
  testID,
}: {
  title: string;
  icon: IconName;
  children: ReactNode;
  testID?: string;
}) {
  const { spacing } = useTheme();
  return (
    <Card testID={testID} style={{ gap: spacing.md }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
        <Icon name={icon} size="md" color="primary" />
        <Text variant="title3" accessibilityRole="header" style={{ flex: 1 }}>
          {title}
        </Text>
      </View>
      {children}
    </Card>
  );
}

/**
 * The statistics of a traveler (STA-1 to STA-3, PRD 24): every figure `userStatistics` offers.
 * The user is the route's `[userId]`. The server answers null when the user's content is hidden
 * from the viewer (a designed private state) and `NOT_FOUND` for an unknown, blocked or
 * suspended user. Numbers are formatted for the current language.
 */
export function StatisticsScreen() {
  const { t } = useTranslation();
  const { userId } = useLocalSearchParams<{ userId?: string }>();
  const format = useFormat();
  const { spacing } = useTheme();
  const query = useQuery(UserStatisticsDocument, {
    variables: { userId: userId ?? '' },
    skip: !userId,
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const { refetch } = query;
  const { refreshing, onRefresh } = useRefresh(refetch);
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));
  const loaded = query.data !== undefined;
  const gone = !loaded && !!query.error && normalizeError(query.error).code === 'NOT_FOUND';
  const header = <Stack.Screen options={{ title: t('screens.statistics.title') }} />;

  if (gone) {
    return (
      <>
        {header}
        <Screen testID="screen-statistics" edges={['bottom']}>
          <EmptyState
            testID="statistics-gone"
            tone="neutral"
            icon="account-off-outline"
            title={t('social.profile.goneTitle')}
            body={t('social.profile.goneBody')}
            action={{
              label: t('social.profile.goneAction'),
              icon: 'arrow-left',
              onPress: () => (router.canGoBack() ? router.back() : router.replace(routes.profile)),
            }}
          />
        </Screen>
      </>
    );
  }

  return (
    <>
      {header}
      <Screen
        testID="screen-statistics"
        edges={['bottom']}
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      >
        <View style={{ paddingVertical: spacing.lg }}>
          <DataState
            data={query.data}
            loading={query.loading}
            error={query.error}
            onRetry={() => void refetch().catch(() => undefined)}
            skeleton={<StatisticsSkeleton />}
            testID="statistics-state"
          >
            {(data) => {
              const figures = data.userStatistics;
              if (!figures) {
                return (
                  <EmptyState
                    testID="statistics-private"
                    tone="accent"
                    icon="lock-outline"
                    title={t('statistics.privateTitle')}
                    body={t('statistics.privateBody')}
                  />
                );
              }
              const maxCategory = Math.max(
                1,
                ...figures.categoryDistribution.map((row) => row.placesCount),
              );
              return (
                <View style={{ gap: spacing.lg }}>
                  <Group
                    testID="statistics-totals"
                    title={t('statistics.totalsTitle')}
                    icon="chart-line"
                  >
                    <View style={{ flexDirection: 'row', flexWrap: 'wrap', gap: spacing.md }}>
                      {[
                        ['checkIns', figures.totalCheckIns],
                        ['places', figures.uniquePlaces],
                        ['cities', figures.citiesVisited],
                        ['countries', figures.countriesVisited],
                        ['badges', figures.badgesEarned],
                        ['challenges', figures.challengesCompleted],
                      ].map(([key, value]) => (
                        <StatTile
                          key={key}
                          testID={`statistics-${key}`}
                          style={{ flexGrow: 1, flexBasis: '45%' }}
                          value={value as number}
                          label={t(`statistics.figures.${key}`)}
                        />
                      ))}
                    </View>
                  </Group>

                  <Group
                    testID="statistics-points"
                    title={t('statistics.pointsTitle')}
                    icon="star-circle-outline"
                  >
                    <View style={{ flexDirection: 'row', gap: spacing.md }}>
                      <StatTile
                        testID="statistics-total-points"
                        style={{ flex: 1 }}
                        value={figures.totalPoints}
                        label={t('statistics.figures.totalPoints')}
                      />
                      <StatTile
                        testID="statistics-monthly-points"
                        style={{ flex: 1 }}
                        value={figures.monthlyPoints}
                        label={t('statistics.figures.monthlyPoints')}
                      />
                    </View>
                  </Group>

                  <Group
                    testID="statistics-highlights"
                    title={t('statistics.highlightsTitle')}
                    icon="map-marker-star-outline"
                  >
                    <ListItem
                      testID="statistics-streak"
                      icon="fire"
                      title={t('statistics.figures.streak')}
                      subtitle={format.count('statistics.days', figures.longestStreakDays)}
                    />
                    <ListItem
                      testID="statistics-top-place"
                      icon="map-marker-outline"
                      title={t('statistics.figures.topPlace')}
                      subtitle={
                        figures.mostVisitedPlace
                          ? t('statistics.nameAndVisits', {
                              name: figures.mostVisitedPlace.place.name,
                              visits: format.count(
                                'statistics.visits',
                                figures.mostVisitedPlace.visitCount,
                              ),
                            })
                          : t('statistics.none')
                      }
                      onPress={
                        figures.mostVisitedPlace
                          ? () => router.push(routes.place(figures.mostVisitedPlace!.place.id))
                          : undefined
                      }
                    />
                    <ListItem
                      testID="statistics-top-city"
                      icon="city-variant-outline"
                      title={t('statistics.figures.topCity')}
                      subtitle={
                        figures.mostVisitedCity
                          ? t('statistics.nameAndVisits', {
                              name: figures.mostVisitedCity.name,
                              visits: format.count(
                                'statistics.visits',
                                figures.mostVisitedCity.visitCount,
                              ),
                            })
                          : t('statistics.none')
                      }
                      onPress={
                        figures.mostVisitedCity
                          ? () => router.push(routes.city(figures.mostVisitedCity!.key))
                          : undefined
                      }
                    />
                  </Group>

                  <Group
                    testID="statistics-categories"
                    title={t('statistics.categoriesTitle')}
                    icon="shape-outline"
                  >
                    {figures.categoryDistribution.length === 0 ? (
                      <Text variant="body" color="textSecondary">
                        {t('statistics.categoriesEmpty')}
                      </Text>
                    ) : (
                      figures.categoryDistribution.map((row) => (
                        <View
                          key={row.category.code}
                          testID={`statistics-category-${row.category.code}`}
                          accessible
                          accessibilityLabel={t('statistics.categoryLabel', {
                            category: row.category.name,
                            count: format.count('map.counts.places', row.placesCount),
                          })}
                          style={{ gap: spacing.xs }}
                        >
                          <View
                            style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}
                          >
                            <Icon
                              name={categoryIcon(row.category.code)}
                              size="sm"
                              color="textSecondary"
                            />
                            <Text variant="body" style={{ flex: 1 }}>
                              {row.category.name}
                            </Text>
                            <Text variant="numeralSmall">{format.number(row.placesCount)}</Text>
                          </View>
                          <ProgressBar value={row.placesCount} max={maxCategory} />
                        </View>
                      ))
                    )}
                  </Group>

                  <Group
                    testID="statistics-provinces"
                    title={t('statistics.provincesTitle')}
                    icon="flag-outline"
                  >
                    <Text variant="bodyStrong" testID="statistics-provinces-count">
                      {t('statistics.provincesOf', {
                        visited: format.number(figures.provinces.visited),
                        total: format.number(figures.provinces.total),
                      })}
                    </Text>
                    <ProgressBar
                      testID="statistics-provinces-bar"
                      tone="accent"
                      value={figures.provinces.visited}
                      max={figures.provinces.total}
                      accessibilityLabel={t('statistics.provincesOf', {
                        visited: format.number(figures.provinces.visited),
                        total: format.number(figures.provinces.total),
                      })}
                    />
                    <ProvinceGrid
                      total={figures.provinces.total}
                      visitedCodes={figures.provinces.visitedCodes}
                    />
                  </Group>
                </View>
              );
            }}
          </DataState>
        </View>
      </Screen>
    </>
  );
}

import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { FlatList, View } from 'react-native';

import { useSession } from '@/features/auth/session-store';
import { useRefetchOnRefocus } from '@/features/places/use-refetch-on-refocus';
import { DataState, useRefresh } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  BadgeArt,
  Card,
  EmptyState,
  ProgressBar,
  Screen,
  SegmentedControl,
  Skeleton,
  SkeletonGroup,
  Text,
  ThemedRefreshControl,
  useTheme,
} from '@/ui';

import { groupByGroup } from './badge-presentation';
import { BadgeTile, type BadgeTileData } from './badge-tile';
import { useBadgeCollection } from './use-badge-collection';

type Filter = 'all' | 'earned' | 'locked';

/** Badges per grid row; the tile is sized for three across at the narrowest phone. */
const columns = 3;
const cellWidth = `${100 / columns}%` as const;

type Row =
  | { kind: 'heading'; key: string; group: string }
  | { kind: 'badges'; key: string; items: BadgeTileData[] };

/** The grid rows of the collection: a heading per group, then the badges three to a row. */
function toRows(items: readonly BadgeTileData[], filter: Filter): Row[] {
  const visible = items.filter((item) =>
    filter === 'all' ? true : filter === 'earned' ? item.isEarned : !item.isEarned,
  );
  return groupByGroup(visible).flatMap(({ group, items: members }) => {
    const rows: Row[] = [{ kind: 'heading', key: `h-${group}`, group }];
    for (let start = 0; start < members.length; start += columns) {
      const slice = members.slice(start, start + columns);
      rows.push({ kind: 'badges', key: `r-${slice[0].badge.id}`, items: slice });
    }
    return rows;
  });
}

function CollectionSkeleton() {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID="badges-skeleton" style={{ gap: spacing.lg }}>
      <Skeleton shape="block" height={sizes.avatarXl} />
      <View style={{ flexDirection: 'row', gap: spacing.md }}>
        {[0, 1, 2].map((index) => (
          <View key={index} style={{ flex: 1, alignItems: 'center', gap: spacing.xs }}>
            <Skeleton shape="circle" width={sizes.avatarLg} height={sizes.avatarLg} />
            <Skeleton width="70%" />
          </View>
        ))}
      </View>
    </SkeletonGroup>
  );
}

/**
 * The badge collection (BDG-7, PRD 18.4) of the viewer, or of another user with `?userId=`. The
 * server sends the whole catalog in order with each badge's state; the screen groups it, filters
 * by earned or locked, and draws the "x / 50" summary, the hometown plate and the monthly winner
 * badges apart from the collection (special achievements). Hidden content is the server's
 * `isContentHidden` (the lists are empty, the counts stay); `NOT_FOUND` is a designed state.
 */
export function BadgeCollectionScreen() {
  const { t } = useTranslation();
  const params = useLocalSearchParams<{ userId?: string }>();
  const { userId: viewerId } = useSession();
  const userId = params.userId || viewerId;
  const own = !params.userId || params.userId === viewerId;
  const { spacing } = useTheme();
  const format = useFormat();
  const [filter, setFilter] = useState<Filter>('all');
  const { collection, loading, error, refetch } = useBadgeCollection(userId);
  const { refreshing, onRefresh } = useRefresh(refetch);
  useRefetchOnRefocus(() => void refetch().catch(() => undefined));

  const rows = useMemo(
    () => (collection ? toRows(collection.badges, filter) : []),
    [collection, filter],
  );
  const gone = !collection && !!error && normalizeError(error).code === 'NOT_FOUND';
  const open = (id: string, month?: string | null) =>
    router.push(
      routes.badge(id, {
        userId: own ? undefined : (userId ?? undefined),
        month: month ?? undefined,
      }),
    );

  const header = <Stack.Screen options={{ title: t('screens.badges.title') }} />;

  if (gone) {
    return (
      <>
        {header}
        <Screen testID="screen-badges" edges={['bottom']}>
          <EmptyState
            testID="badges-gone"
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

  const emptyKey = filter === 'earned' ? (own ? 'earnedOwn' : 'earnedOther') : 'other';

  return (
    <>
      {header}
      <Screen testID="screen-badges" edges={['bottom']} scroll={false}>
        <FlatList
          testID="badges-list"
          data={collection && !collection.isContentHidden ? rows : []}
          keyExtractor={(row) => row.key}
          refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
          contentContainerStyle={{ gap: spacing.sm, paddingBottom: spacing.xl }}
          ListHeaderComponent={
            <DataState
              data={collection}
              loading={loading}
              error={error}
              onRetry={() => void refetch().catch(() => undefined)}
              skeleton={<CollectionSkeleton />}
              testID="badges-state"
            >
              {(page) => {
                const summary = {
                  earned: format.number(page.earnedCount),
                  total: format.number(page.totalCount),
                };
                return (
                  <View style={{ gap: spacing.lg, paddingBottom: spacing.sm }}>
                    <Card testID="badges-summary" style={{ gap: spacing.md }}>
                      <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.md }}>
                        <View style={{ flex: 1, gap: spacing.xs }}>
                          <Text
                            variant="numeral"
                            testID="badges-summary-count"
                            accessibilityLabel={t('badges.summaryLabel', summary)}
                          >
                            {t('badges.summary', summary)}
                          </Text>
                          <Text variant="caption" color="textSecondary">
                            {t('badges.summaryCaption')}
                          </Text>
                        </View>
                        {page.hometown ? (
                          <View
                            testID="badges-hometown"
                            accessible
                            accessibilityLabel={t('badgeArt.hometown', {
                              province: page.hometown.name,
                            })}
                            style={{ alignItems: 'center', gap: spacing.xxs }}
                          >
                            <BadgeArt
                              artworkKey={page.hometown.artworkKey}
                              group="ACHIEVEMENT"
                              size="md"
                              decorative
                            />
                            <Text variant="caption" color="textSecondary">
                              {page.hometown.name}
                            </Text>
                          </View>
                        ) : null}
                      </View>
                      <ProgressBar
                        testID="badges-progress"
                        value={page.earnedCount}
                        max={page.totalCount}
                        tone="accent"
                        accessibilityLabel={t('badges.summaryLabel', summary)}
                      />
                    </Card>

                    {page.isContentHidden ? (
                      <EmptyState
                        testID="badges-private"
                        tone="accent"
                        icon="lock-outline"
                        title={t('badges.privateTitle')}
                        body={t('badges.privateBody')}
                      />
                    ) : (
                      <>
                        {page.monthlyBadges.length > 0 ? (
                          <View testID="badges-monthly" style={{ gap: spacing.sm }}>
                            <Text variant="title3" accessibilityRole="header">
                              {t('badges.specialTitle')}
                            </Text>
                            <Text variant="caption" color="textSecondary">
                              {t('badges.specialBody')}
                            </Text>
                            <View style={{ flexDirection: 'row', flexWrap: 'wrap' }}>
                              {page.monthlyBadges.map((item) => (
                                <View
                                  key={`${item.badge.id}-${item.month}`}
                                  style={{ width: cellWidth }}
                                >
                                  <BadgeTile
                                    testID={`badge-monthly-${item.badge.id}-${item.month}`}
                                    item={item}
                                    onPress={() => open(item.badge.id, item.month)}
                                  />
                                </View>
                              ))}
                            </View>
                          </View>
                        ) : null}
                        <Text variant="title3" accessibilityRole="header">
                          {t('badges.collectionTitle')}
                        </Text>
                        <SegmentedControl
                          testID="badges-filter"
                          accessibilityLabel={t('badges.filterLabel')}
                          value={filter}
                          onChange={setFilter}
                          options={[
                            { value: 'all', label: t('badges.filter.all') },
                            { value: 'earned', label: t('badges.filter.earned') },
                            { value: 'locked', label: t('badges.filter.locked') },
                          ]}
                        />
                        {rows.length === 0 ? (
                          <EmptyState
                            testID="badges-empty"
                            tone="neutral"
                            icon="medal-outline"
                            title={t(`badges.empty.${emptyKey}Title`)}
                            body={t(`badges.empty.${emptyKey}Body`)}
                          />
                        ) : null}
                      </>
                    )}
                  </View>
                );
              }}
            </DataState>
          }
          renderItem={({ item: row }) =>
            row.kind === 'heading' ? (
              <Text
                variant="label"
                color="textSecondary"
                accessibilityRole="header"
                style={{ paddingTop: spacing.md }}
              >
                {t(`badges.groups.${row.group}`, { defaultValue: row.group })}
              </Text>
            ) : (
              <View style={{ flexDirection: 'row' }}>
                {row.items.map((item) => (
                  <View key={item.badge.id} style={{ width: cellWidth }}>
                    <BadgeTile
                      testID={`badge-${item.badge.id}`}
                      item={item}
                      onPress={() => open(item.badge.id)}
                    />
                  </View>
                ))}
              </View>
            )
          }
        />
      </Screen>
    </>
  );
}

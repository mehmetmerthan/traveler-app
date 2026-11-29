import { useQuery } from '@apollo/client/react';
import { router, Stack, useLocalSearchParams } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useSession } from '@/features/auth/session-store';
import { DataState, useRefresh } from '@/features/system/data-state';
import { normalizeError } from '@/lib/api';
import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  BadgeArt,
  Card,
  EmptyState,
  Icon,
  ListItem,
  Notice,
  ProgressBar,
  Screen,
  Skeleton,
  SkeletonGroup,
  Tag,
  Text,
  ThemedRefreshControl,
  categoryIcon,
  useTheme,
} from '@/ui';

import { BadgeDetailDocument } from './badge-operations';
import { badgeArtFor, monthLabel } from './badge-presentation';

function DetailSkeleton() {
  const { spacing, sizes } = useTheme();
  return (
    <SkeletonGroup testID="badge-skeleton" style={{ gap: spacing.lg, alignItems: 'center' }}>
      <Skeleton shape="circle" width={sizes.avatarXl * 2} height={sizes.avatarXl * 2} />
      <Skeleton width="60%" height={spacing.xl} />
      <Skeleton width="90%" />
      <Skeleton shape="block" height={sizes.avatarXl} style={{ alignSelf: 'stretch' }} />
    </SkeletonGroup>
  );
}

/**
 * The detail of one badge (BDG-8): large art in its state, name, description, the earning
 * condition (the server's sentence), the earned date or the progress, the reward, and the place
 * or city a landmark or city badge belongs to. `?userId=` shows another traveler's state and
 * `?month=` picks a monthly winner badge. Catalog data is always shown; the state is the
 * server's, and `isContentHidden` replaces it with a private note. An unknown badge or user is
 * `NOT_FOUND`.
 */
export function BadgeDetailScreen({ badgeId }: { badgeId: string }) {
  const { t } = useTranslation();
  const params = useLocalSearchParams<{ userId?: string; month?: string }>();
  const { userId: viewerId } = useSession();
  const ownerId = params.userId && params.userId !== viewerId ? params.userId : undefined;
  const format = useFormat();
  const { spacing, sizes, colors, radii } = useTheme();
  const query = useQuery(BadgeDetailDocument, {
    variables: {
      id: badgeId,
      ...(ownerId ? { userId: ownerId } : {}),
      ...(params.month ? { month: params.month } : {}),
    },
    fetchPolicy: 'cache-and-network',
    notifyOnNetworkStatusChange: true,
  });
  const { refetch } = query;
  const { refreshing, onRefresh } = useRefresh(refetch);
  const detail = query.data?.badge;
  const gone = !detail && !!query.error && normalizeError(query.error).code === 'NOT_FOUND';
  const header = <Stack.Screen options={{ title: t('screens.badge.title') }} />;

  if (gone) {
    return (
      <>
        {header}
        <Screen testID="screen-badge" edges={['bottom']}>
          <EmptyState
            testID="badge-gone"
            tone="neutral"
            icon="medal-outline"
            title={t('badges.detail.goneTitle')}
            body={t('badges.detail.goneBody')}
            action={{
              label: t('social.profile.goneAction'),
              icon: 'arrow-left',
              onPress: () => (router.canGoBack() ? router.back() : router.replace(routes.badges)),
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
        testID="screen-badge"
        edges={['bottom']}
        refreshControl={<ThemedRefreshControl refreshing={refreshing} onRefresh={onRefresh} />}
      >
        <View style={{ paddingVertical: spacing.lg }}>
          <DataState
            data={detail}
            loading={query.loading}
            error={query.error}
            onRetry={() => void refetch().catch(() => undefined)}
            skeleton={<DetailSkeleton />}
            testID="badge-state"
          >
            {(item) => {
              const { badge } = item;
              const { state, fraction } = badgeArtFor(item);
              const month = monthLabel(item.month, format.lang);
              const points = format.points(badge.rewardPoints);
              const place = item.relatedPlace;
              const city = item.relatedCity;
              return (
                <View style={{ gap: spacing.lg }}>
                  <View style={{ alignItems: 'center', gap: spacing.md }}>
                    <BadgeArt
                      testID="badge-art"
                      artworkKey={badge.artworkKey}
                      group={badge.group}
                      tier={badge.tier}
                      state={state}
                      progress={fraction}
                      size="xl"
                      name={badge.name}
                      monthLabel={month}
                    />
                    <View style={{ alignItems: 'center', gap: spacing.xs }}>
                      <Text
                        variant="title1"
                        accessibilityRole="header"
                        testID="badge-name"
                        style={{ textAlign: 'center' }}
                      >
                        {badge.name}
                      </Text>
                      <View style={{ flexDirection: 'row', gap: spacing.sm, flexWrap: 'wrap' }}>
                        <Tag
                          testID="badge-group"
                          tone="neutral"
                          label={t(`badges.groupSingle.${badge.group}`, {
                            defaultValue: badge.group,
                          })}
                        />
                        {badge.tier === 'SPECIAL' ? (
                          <Tag
                            testID="badge-tier"
                            tone="accent"
                            icon="star-four-points-outline"
                            label={t('badges.detail.special')}
                          />
                        ) : null}
                      </View>
                    </View>
                    <Text
                      variant="bodyLarge"
                      color="textSecondary"
                      testID="badge-description"
                      style={{ textAlign: 'center' }}
                    >
                      {badge.description}
                    </Text>
                  </View>

                  {item.isContentHidden ? (
                    <Notice
                      testID="badge-hidden"
                      tone="info"
                      title={t('badges.detail.hiddenTitle')}
                      body={t('badges.detail.hiddenBody')}
                    />
                  ) : (
                    <Card testID="badge-status" style={{ gap: spacing.md }}>
                      {item.isEarned ? (
                        <View style={{ gap: spacing.sm }}>
                          <Tag
                            tone="success"
                            icon="check-circle-outline"
                            label={t('badges.detail.earned')}
                          />
                          {item.earnedAt ? (
                            <Text variant="body" testID="badge-earned-at">
                              {t('badges.detail.earnedOn', {
                                date: format.date(item.earnedAt, 'long'),
                              })}
                            </Text>
                          ) : null}
                        </View>
                      ) : (
                        <View style={{ gap: spacing.sm }}>
                          <Tag
                            tone="neutral"
                            icon="lock-outline"
                            label={t('badges.detail.notEarned')}
                          />
                          {item.progress && item.progress.target > 1 ? (
                            <>
                              <Text variant="bodyStrong" testID="badge-progress-text">
                                {t('badges.detail.progress', {
                                  current: format.number(item.progress.current),
                                  target: format.number(item.progress.target),
                                })}
                              </Text>
                              <ProgressBar
                                testID="badge-progress"
                                value={item.progress.current}
                                max={item.progress.target}
                                tone="accent"
                                accessibilityLabel={t('badges.detail.progress', {
                                  current: format.number(item.progress.current),
                                  target: format.number(item.progress.target),
                                })}
                              />
                            </>
                          ) : null}
                        </View>
                      )}
                    </Card>
                  )}

                  <Card style={{ gap: spacing.sm }}>
                    <Text variant="title3" accessibilityRole="header">
                      {t('badges.detail.howTitle')}
                    </Text>
                    <Text variant="body" testID="badge-condition">
                      {item.condition.text}
                    </Text>
                    <View style={{ flexDirection: 'row' }}>
                      <Tag
                        testID="badge-reward"
                        tone="accent"
                        icon="star-circle-outline"
                        label={t('badges.detail.reward', { points })}
                      />
                    </View>
                  </Card>

                  {place ? (
                    <Card testID="badge-place" padding="md" style={{ gap: spacing.xs }}>
                      <Text
                        variant="title3"
                        accessibilityRole="header"
                        style={{ paddingHorizontal: spacing.sm }}
                      >
                        {t('badges.detail.placeTitle')}
                      </Text>
                      <ListItem
                        testID="badge-place-open"
                        title={place.name}
                        subtitle={[place.category.name, place.locality ?? place.adminArea]
                          .filter(Boolean)
                          .join(', ')}
                        leading={
                          <View
                            style={{
                              width: sizes.avatarMd,
                              height: sizes.avatarMd,
                              borderRadius: radii.pill,
                              alignItems: 'center',
                              justifyContent: 'center',
                              backgroundColor: colors.primarySoft,
                            }}
                          >
                            <Icon name={categoryIcon(place.category.code)} color="onPrimarySoft" />
                          </View>
                        }
                        accessibilityHint={t('badges.detail.openPlace')}
                        onPress={() => router.push(routes.place(place.id))}
                      />
                    </Card>
                  ) : null}

                  {city ? (
                    <Card testID="badge-city" padding="md" style={{ gap: spacing.xs }}>
                      <ListItem
                        testID="badge-city-open"
                        icon="city-variant-outline"
                        title={city.name}
                        subtitle={t('badges.detail.cityTitle')}
                        accessibilityHint={t('badges.detail.openCity')}
                        onPress={() => router.push(routes.city(city.code))}
                      />
                    </Card>
                  ) : null}
                </View>
              );
            }}
          </DataState>
        </View>
      </Screen>
    </>
  );
}

/** The route's screen: the badge id comes from the path. */
export function BadgeScreen() {
  const { badgeId } = useLocalSearchParams<{ badgeId?: string }>();
  return <BadgeDetailScreen badgeId={badgeId ?? ''} />;
}

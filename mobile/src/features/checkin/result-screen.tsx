import { router, Stack, useLocalSearchParams, useNavigation } from 'expo-router';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import { routes } from '@/lib/routes';
import {
  Button,
  Card,
  EmptyState,
  Icon,
  ListItem,
  ProgressBar,
  Screen,
  Tag,
  Text,
  categoryIcon,
  useTheme,
} from '@/ui';

import { useComposeStore, type CheckInResultData } from './compose-store';

/** Closes the whole check-in modal: the flow's own stack has a parent, the modal route. */
function useCloseFlow() {
  const navigation = useNavigation();
  return () => (navigation.getParent() ?? navigation).goBack();
}

function SectionTitle({ children }: { children: string }) {
  return (
    <Text variant="title3" accessibilityRole="header">
      {children}
    </Text>
  );
}

function Points({ result }: { result: CheckInResultData }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const { lines, total } = result.points;
  if (lines.length === 0 && total <= 0) return null;

  return (
    <View testID="result-points" style={{ gap: spacing.md }}>
      <SectionTitle>{t('checkin.result.points.title')}</SectionTitle>
      <Card>
        <View style={{ gap: spacing.md }}>
          {lines.map((line, index) => (
            <View
              key={`${line.reason}-${index}`}
              style={{ flexDirection: 'row', justifyContent: 'space-between', gap: spacing.md }}
            >
              <Text variant="body" style={{ flex: 1 }}>
                {t(`checkin.result.lines.${line.reason}`, {
                  defaultValue: t('checkin.result.lines.fallback'),
                })}
              </Text>
              <Text variant="numeralSmall">+{format.points(line.amount)}</Text>
            </View>
          ))}
          <View
            style={{
              flexDirection: 'row',
              justifyContent: 'space-between',
              alignItems: 'baseline',
            }}
          >
            <Text variant="bodyStrong">{t('checkin.result.points.total')}</Text>
            <Text
              variant="numeral"
              color="accent"
              testID="result-points-total"
              accessibilityLabel={format.count('checkin.result.points.count', total)}
            >
              {format.points(total)}
            </Text>
          </View>
        </View>
      </Card>
    </View>
  );
}

function Rewards({ result }: { result: CheckInResultData }) {
  const { t } = useTranslation();
  const format = useFormat();
  const { spacing } = useTheme();
  const progress = result.challengeProgress;

  return (
    <>
      {result.newBadges.length > 0 ? (
        <View testID="result-badges" style={{ gap: spacing.md }}>
          <SectionTitle>{t('checkin.result.badges.title')}</SectionTitle>
          {result.newBadges.map((badge) => (
            <Card key={badge.id} padding="none">
              <ListItem
                title={badge.name}
                icon="medal-outline"
                trailing={
                  <Tag
                    tone="accent"
                    label={t('checkin.result.badges.reward', {
                      points: format.points(badge.rewardPoints),
                    })}
                  />
                }
              />
            </Card>
          ))}
        </View>
      ) : null}

      {result.completedChallenges.length > 0 ? (
        <View testID="result-completed" style={{ gap: spacing.md }}>
          <SectionTitle>{t('checkin.result.completed.title')}</SectionTitle>
          {result.completedChallenges.map((challenge) => (
            <Card key={challenge.id} padding="none">
              <ListItem
                title={challenge.title}
                icon="flag-checkered"
                trailing={
                  <Tag
                    tone="success"
                    label={t('checkin.result.badges.reward', {
                      points: format.points(challenge.rewardPoints),
                    })}
                  />
                }
              />
            </Card>
          ))}
        </View>
      ) : null}

      {progress.length > 0 ? (
        <View testID="result-progress" style={{ gap: spacing.md }}>
          <SectionTitle>{t('checkin.result.progress.title')}</SectionTitle>
          {progress.map((challenge) => (
            <Card key={challenge.id}>
              <View style={{ gap: spacing.sm }}>
                <View
                  style={{ flexDirection: 'row', justifyContent: 'space-between', gap: spacing.md }}
                >
                  <Text variant="bodyStrong" style={{ flex: 1 }}>
                    {challenge.title}
                  </Text>
                  <Text variant="numeralSmall" color="textSecondary">
                    {t('checkin.result.progress.value', {
                      current: format.number(challenge.current),
                      target: format.number(challenge.target),
                    })}
                  </Text>
                </View>
                <ProgressBar
                  value={challenge.current}
                  max={challenge.target}
                  accessibilityLabel={challenge.title}
                />
              </View>
            </Card>
          ))}
        </View>
      ) : null}
    </>
  );
}

function ResultBody({ result }: { result: CheckInResultData }) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  const closeFlow = useCloseFlow();
  const { checkIn } = result;

  return (
    <View style={{ gap: spacing.xl, paddingTop: spacing.xl }}>
      <View style={{ alignItems: 'center', gap: spacing.md }}>
        <View
          style={{
            width: sizes.avatarXl,
            height: sizes.avatarXl,
            borderRadius: radii.pill,
            alignItems: 'center',
            justifyContent: 'center',
            backgroundColor: colors.accentSoft,
          }}
        >
          <Icon name={categoryIcon(checkIn.place.category.code)} size="xl" color="onAccentSoft" />
        </View>
        <Text variant="display" align="center" accessibilityRole="header">
          {t('checkin.result.hero')}
        </Text>
        <Text variant="bodyLarge" color="textSecondary" align="center">
          {t('checkin.result.heroAt', { place: checkIn.place.name })}
        </Text>
        {checkIn.caption ? (
          <Text variant="body" align="center" testID="result-caption">
            {checkIn.caption}
          </Text>
        ) : null}
      </View>

      {result.scoringEligible ? (
        <View style={{ alignItems: 'center' }}>
          <Tag
            testID="result-eligible"
            tone="success"
            icon="check-circle-outline"
            label={t('checkin.result.eligible')}
          />
        </View>
      ) : (
        <Card testID="result-not-eligible">
          <View style={{ gap: spacing.sm }}>
            <View style={{ flexDirection: 'row', alignItems: 'center', gap: spacing.sm }}>
              <Icon name="information-outline" color="info" />
              <Text variant="bodyStrong" accessibilityRole="header">
                {t('checkin.result.notEligible')}
              </Text>
            </View>
            <Text variant="body" color="textSecondary">
              {t(`checkin.result.reason.${result.nonScoringReason ?? 'fallback'}`, {
                defaultValue: t('checkin.result.reason.fallback'),
              })}
            </Text>
          </View>
        </Card>
      )}

      <Points result={result} />
      <Rewards result={result} />

      <View style={{ gap: spacing.sm }}>
        <Button
          testID="result-done"
          label={t('checkin.result.done')}
          size="lg"
          fullWidth
          onPress={closeFlow}
        />
        <Button
          testID="result-view"
          label={t('checkin.result.view')}
          variant="secondary"
          size="lg"
          fullWidth
          onPress={() => {
            closeFlow();
            router.push(routes.checkIn(checkIn.id));
          }}
        />
      </View>
    </View>
  );
}

/**
 * Step 3: shows exactly what the server returned for the check-in. Sections that are empty
 * (points before they are awarded, badges, challenges) are left out. A replay is shown like the
 * original. When the result is gone (a deep link, or the app restarted) the screen says so and
 * offers the check-in itself instead.
 */
export function CheckInResultScreen() {
  const { t } = useTranslation();
  const { checkInId } = useLocalSearchParams<{ checkInId?: string }>();
  const result = useComposeStore((state) => state.result);
  const closeFlow = useCloseFlow();
  const current = result && (!checkInId || result.checkIn.id === checkInId) ? result : null;

  return (
    <>
      <Stack.Screen options={{ title: t('checkin.result.title') }} />
      <Screen testID="screen-result" edges={['bottom']}>
        {current ? (
          <ResultBody result={current} />
        ) : (
          <View style={{ flex: 1, justifyContent: 'center' }}>
            <EmptyState
              testID="result-missing"
              icon="check-circle-outline"
              title={t('checkin.result.missing.title')}
              body={t('checkin.result.missing.body')}
              action={
                checkInId
                  ? {
                      label: t('checkin.result.view'),
                      onPress: () => {
                        closeFlow();
                        router.push(routes.checkIn(checkInId));
                      },
                    }
                  : { label: t('checkin.result.done'), onPress: closeFlow }
              }
            />
          </View>
        )}
      </Screen>
    </>
  );
}

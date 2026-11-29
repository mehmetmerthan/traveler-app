import { router, Stack, useLocalSearchParams, useNavigation } from 'expo-router';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { routes } from '@/lib/routes';
import { Button, EmptyState, Icon, Screen, Tag, Text, categoryIcon, useTheme } from '@/ui';

import { useComposeStore, type CheckInResultData } from './compose-store';
import { NotEligible, Points, Rewards } from './result-parts';
import { useResultCelebration } from './use-result-celebration';

/** Closes the whole check-in modal: the flow's own stack has a parent, the modal route. */
function useCloseFlow() {
  const navigation = useNavigation();
  return () => (navigation.getParent() ?? navigation).goBack();
}

function ResultBody({ result }: { result: CheckInResultData }) {
  const { t } = useTranslation();
  const { colors, spacing, sizes, radii } = useTheme();
  const closeFlow = useCloseFlow();
  const { checkIn } = result;
  const celebrating = useResultCelebration(result);
  // Rewards follow the celebrations; when none played they are there from the start.
  const [played] = useState(celebrating);

  // Leaving for a badge or the challenges closes the flow first, like View check-in.
  const openAfterClosing = (href: ReturnType<typeof routes.badge>) => {
    closeFlow();
    router.push(href);
  };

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
        <NotEligible reason={result.nonScoringReason} />
      )}

      <Points result={result} />
      {celebrating ? null : (
        <Rewards
          result={result}
          moveFocus={played}
          onOpenBadge={(badgeId) => openAfterClosing(routes.badge(badgeId))}
          onOpenChallenges={() => openAfterClosing(routes.challenges)}
        />
      )}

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
          <ResultBody key={current.checkIn.id} result={current} />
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

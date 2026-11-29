import { useEffect, useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { View } from 'react-native';

import { useFormat } from '@/lib/format/use-format';
import {
  BadgeArt,
  Icon,
  useCelebration,
  useReduceMotionState,
  useTheme,
  type CelebrationOptions,
} from '@/ui';

import type { CheckInResultData } from './compose-store';
import { useComposeStore } from './compose-store';
import { celebrationLeadMs } from './result-settings';

/** The round emblem of a completed challenge (a challenge has no artwork of its own). */
function ChallengeEmblem() {
  const { colors, sizes, radii } = useTheme();
  return (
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
      <Icon name="trophy-outline" size="xl" color="onAccentSoft" />
    </View>
  );
}

/** Whether this result plays a celebration: only a fresh, scoring check-in with something won. */
export function hasCelebration(result: CheckInResultData): boolean {
  return (
    !result.isReplay &&
    result.scoringEligible &&
    (result.newBadges.length > 0 || result.completedChallenges.length > 0)
  );
}

/**
 * Plays the celebrations of a fresh result one at a time: new badges first, then completed
 * challenges (DESIGN_SYSTEM 10.3). Returns `celebrating`, true until the last one closed (or the
 * result has none), so the screen can keep its reward sections back and show them in order after.
 * A replay (`isReplay`) never celebrates again: the same content is shown quietly. The id of a
 * celebrated check-in is kept in the compose store, so a remounted screen does not repeat it.
 */
export function useResultCelebration(result: CheckInResultData): boolean {
  const { t } = useTranslation();
  const format = useFormat();
  const celebration = useCelebration();
  const reduceMotion = useReduceMotionState();
  const celebratedId = useComposeStore((state) => state.celebratedId);
  const markCelebrated = useComposeStore((state) => state.markCelebrated);
  const checkInId = result.checkIn.id;
  // Decided once, when the screen shows the result: marking it celebrated must not end the sequence.
  const [planned] = useState(() => hasCelebration(result) && celebratedId !== checkInId);
  const [celebrating, setCelebrating] = useState(planned);

  const items = useMemo<CelebrationOptions[]>(() => {
    const total = result.newBadges.length + result.completedChallenges.length;
    const place = (index: number): Partial<CelebrationOptions> => ({
      step:
        total > 1 ? t('checkin.result.celebration.step', { current: index + 1, total }) : undefined,
      skipAllLabel:
        total > 1 && index < total - 1 ? t('checkin.result.celebration.skipAll') : undefined,
      dismissLabel: index < total - 1 ? t('checkin.result.celebration.next') : undefined,
    });
    const reward = (points: number) => (points > 0 ? `+${format.points(points)}` : undefined);
    const badges = result.newBadges.map((badge, index): CelebrationOptions => ({
      title: t('checkin.result.celebration.badge'),
      subtitle: badge.name,
      detail: badge.description,
      value: reward(badge.rewardPoints),
      art: (
        <BadgeArt
          artworkKey={badge.artworkKey}
          group={badge.group}
          tier={badge.tier}
          size="xl"
          name={badge.name}
          decorative
        />
      ),
      ...place(index),
    }));
    const challenges = result.completedChallenges.map((challenge, index): CelebrationOptions => ({
      title: t('checkin.result.celebration.challenge'),
      subtitle: challenge.title,
      detail: challenge.description,
      value: reward(challenge.rewardPoints),
      art: <ChallengeEmblem />,
      ...place(result.newBadges.length + index),
    }));
    return [...badges, ...challenges];
  }, [result.newBadges, result.completedChallenges, t, format]);

  useEffect(() => {
    if (!planned || reduceMotion === null) return;
    // Under reduce motion nothing counts up, so the first celebration follows almost at once.
    const timer = setTimeout(
      () => {
        markCelebrated(checkInId);
        items.forEach((item, index) =>
          celebration.show({
            ...item,
            onDismiss: index === items.length - 1 ? () => setCelebrating(false) : undefined,
          }),
        );
      },
      reduceMotion ? 0 : celebrationLeadMs,
    );
    return () => clearTimeout(timer);
    // The sequence is queued once per result, when the reduce-motion setting is known.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [planned, reduceMotion, checkInId]);

  return celebrating;
}

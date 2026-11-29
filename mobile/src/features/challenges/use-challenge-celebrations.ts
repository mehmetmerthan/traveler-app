import { createElement, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';

import { useSessionStore } from '@/features/auth/session-store';
import { useFormat } from '@/lib/format/use-format';
import { useCelebration } from '@/ui';

import { celebratedChallenges } from './celebrated-challenges';
import { ChallengeEmblem } from './challenge-emblem';
import type { ChallengeCardItem } from './challenge-model';

/**
 * Starts the device's record for the signed-in user as soon as the signed-in area opens, so a
 * completion that happens after that and is missed on the check-in result is still celebrated
 * the next time Challenges opens (D-079).
 */
export function useSeedChallengeCelebrations() {
  const userId = useSessionStore((state) => state.userId);
  useEffect(() => {
    if (userId) void celebratedChallenges.seed(userId);
  }, [userId]);
}

/**
 * Celebrates completions that reached the app outside the check-in flow: the completed
 * challenges the server returns that this device has not shown yet. Each one plays once, ever:
 * it is remembered before it is shown. Several play in a row with "Skip all" (D-077).
 */
export function useChallengeCelebrations(completed: readonly ChallengeCardItem[]) {
  const { t } = useTranslation();
  const format = useFormat();
  const celebration = useCelebration();
  const userId = useSessionStore((state) => state.userId);
  const latest = useRef(completed);
  useEffect(() => {
    latest.current = completed;
  });
  const signature = completed.map((item) => item.id).join(',');

  useEffect(() => {
    const items = latest.current;
    if (!userId || items.length === 0) return;
    void celebratedChallenges
      .claim(
        userId,
        items.map((item) => ({ id: item.id, completedAt: item.completedAt })),
      )
      .then((ids) => {
        // Remembered before shown: a result that arrives after the screen closed still plays once.
        if (ids.length === 0) return;
        const won = ids
          .map((id) => items.find((item) => item.id === id))
          .filter((item): item is ChallengeCardItem => item !== undefined);
        won.forEach((challenge, index) => {
          const last = index === won.length - 1;
          celebration.show({
            title: t('challenges.celebration.title'),
            subtitle: challenge.title,
            detail: challenge.description,
            value:
              challenge.rewardPoints > 0 ? `+${format.points(challenge.rewardPoints)}` : undefined,
            art: createElement(ChallengeEmblem),
            step:
              won.length > 1
                ? t('challenges.celebration.step', { current: index + 1, total: won.length })
                : undefined,
            skipAllLabel: won.length > 1 && !last ? t('challenges.celebration.skipAll') : undefined,
            dismissLabel: last ? undefined : t('challenges.celebration.next'),
          });
        });
      });
    // The record decides what is new; the effect runs again only when the loaded list changes.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [userId, signature]);
}

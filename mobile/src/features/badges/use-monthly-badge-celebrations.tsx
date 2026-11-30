import { useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { AppState } from 'react-native';

import { useSessionStore } from '@/features/auth/session-store';
import { useFormat } from '@/lib/format/use-format';
import { BadgeArt, useCelebration } from '@/ui';

import { celebratedBadges, monthlyBadgeKey } from './celebrated-badges';
import { useBadgeCollection } from './use-badge-collection';

/**
 * Celebrates a monthly winner badge (first, second or third place) that reached the viewer
 * outside a check-in: the monthly close grants it on the server (UX-3). It reads the viewer's own
 * `monthlyBadges`, which the badge screens share, on entering the signed-in area and whenever the
 * app returns to the foreground. Each badge plays once per device and user: it is remembered
 * before it is shown, and badges granted before this device knew the account never replay.
 */
export function useMonthlyBadgeCelebrations() {
  const { t } = useTranslation();
  const format = useFormat();
  const celebration = useCelebration();
  const userId = useSessionStore((state) => state.userId);
  const { collection, refetch } = useBadgeCollection(userId);
  const monthly = collection?.monthlyBadges;
  const latest = useRef(monthly);
  useEffect(() => {
    latest.current = monthly;
  });

  // The record starts as soon as the signed-in area opens: only badges granted after that are celebrated.
  useEffect(() => {
    if (userId) void celebratedBadges.seed(userId).catch(() => undefined);
  }, [userId]);

  // A monthly close can happen while the app sleeps: coming back asks again.
  useEffect(() => {
    if (!userId) return;
    const subscription = AppState.addEventListener('change', (state) => {
      if (state === 'active') void refetch().catch(() => undefined);
    });
    return () => subscription.remove();
  }, [userId, refetch]);

  const signature = monthly?.map((item) => monthlyBadgeKey(item.badge.id, item.month)).join(',');
  useEffect(() => {
    const items = (latest.current ?? []).filter((item) => item.isEarned);
    if (!userId || items.length === 0) return;
    void celebratedBadges
      .claim(
        userId,
        items.map((item) => ({
          id: monthlyBadgeKey(item.badge.id, item.month),
          earnedAt: item.earnedAt,
        })),
      )
      .then((keys) => {
        // Remembered before shown: it plays once even if the app closes during the celebration.
        const won = keys
          .map((key) => items.find((item) => monthlyBadgeKey(item.badge.id, item.month) === key))
          .filter((item): item is (typeof items)[number] => item !== undefined);
        won.forEach(({ badge }, index) => {
          const last = index === won.length - 1;
          celebration.show({
            title: t('badges.monthlyCelebration.title'),
            subtitle: badge.name,
            detail: badge.description,
            value: badge.rewardPoints > 0 ? `+${format.points(badge.rewardPoints)}` : undefined,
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
            step:
              won.length > 1
                ? t('badges.monthlyCelebration.step', { current: index + 1, total: won.length })
                : undefined,
            skipAllLabel:
              won.length > 1 && !last ? t('badges.monthlyCelebration.skipAll') : undefined,
            dismissLabel: last ? undefined : t('badges.monthlyCelebration.next'),
          });
        });
      })
      // A failing store must never break the signed-in area: the celebration is skipped quietly.
      .catch(() => undefined);
    // The record decides what is new; the effect runs again only when the loaded list changes.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [userId, signature]);
}

import { createCelebrationLedger } from '@/lib/storage/celebration-ledger';
import { createAsyncPreferenceStore, type PreferenceStore } from '@/lib/storage/preferences';

/**
 * The device's memory of which monthly winner badges the viewer has already been shown (UX-3,
 * D-079 pattern): a per-user ledger with a baseline time. A monthly badge is celebrated only when
 * it was granted after the baseline and has not been celebrated yet.
 */
export type EarnedBadge = { id: string; earnedAt: string | null | undefined };

/** One monthly winner badge is one grant per month: its id and month together name it. */
export const monthlyBadgeKey = (badgeId: string, month: string | null) =>
  `${badgeId}:${month ?? ''}`;

export function createCelebratedBadges(store: PreferenceStore = createAsyncPreferenceStore()) {
  const ledger = createCelebrationLedger('gezgin.celebratedBadges', store);
  return {
    seed: ledger.seed,
    claim: (userId: string, badges: readonly EarnedBadge[], now?: Date) =>
      ledger.claim(
        userId,
        badges.map((item) => ({ id: item.id, achievedAt: item.earnedAt })),
        now,
      ),
  };
}

/** The app's own record on the device (AsyncStorage). */
export const celebratedBadges = createCelebratedBadges();

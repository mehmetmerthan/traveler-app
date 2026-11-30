import { createCelebrationLedger } from '@/lib/storage/celebration-ledger';
import { createAsyncPreferenceStore, type PreferenceStore } from '@/lib/storage/preferences';

/**
 * The device's memory of which challenge completions the viewer has already been shown (D-079):
 * a per-user ledger (see `createCelebrationLedger`) of completed instances. A completion is
 * celebrated outside the check-in flow only when it is newer than the baseline and not already
 * celebrated or seen on the check-in result.
 */
export type Completion = { id: string; completedAt: string | null | undefined };

export function createCelebratedChallenges(store: PreferenceStore = createAsyncPreferenceStore()) {
  const ledger = createCelebrationLedger('gezgin.celebratedChallenges', store);
  return {
    seed: ledger.seed,
    markSeen: ledger.markSeen,
    claim: (userId: string, completions: readonly Completion[], now?: Date) =>
      ledger.claim(
        userId,
        completions.map((item) => ({ id: item.id, achievedAt: item.completedAt })),
        now,
      ),
  };
}

/** The app's own record on the device (AsyncStorage). */
export const celebratedChallenges = createCelebratedChallenges();

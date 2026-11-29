import { createAsyncPreferenceStore, type PreferenceStore } from '@/lib/storage/preferences';

/**
 * The device's memory of which challenge completions the viewer has already been shown (D-079).
 * One record per user: `baseline` is when this device first took part for that user, `ids` the
 * completed instances already celebrated or seen on the check-in result. A completion is
 * celebrated outside the check-in flow only when it is newer than the baseline and not in `ids`,
 * so an old account on a new device does not replay its history, and nothing plays twice.
 */
type CelebrationRecord = { baseline: string; ids: string[] };

/** Enough for years of monthly challenges; the oldest ids fall out first. */
const maxRemembered = 200;

const keyFor = (userId: string) => `gezgin.celebratedChallenges.${userId}`;

let queue: Promise<unknown> = Promise.resolve();

/** Read-modify-write steps run one after another, so two screens can never overwrite each other. */
function serialized<T>(step: () => Promise<T>): Promise<T> {
  const next = queue.then(step, step);
  queue = next.catch(() => undefined);
  return next;
}

async function load(store: PreferenceStore, userId: string): Promise<CelebrationRecord | null> {
  try {
    const raw = await store.get(keyFor(userId));
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<CelebrationRecord>;
    if (typeof parsed.baseline !== 'string' || !Array.isArray(parsed.ids)) return null;
    return { baseline: parsed.baseline, ids: parsed.ids.filter((id) => typeof id === 'string') };
  } catch {
    return null;
  }
}

function save(store: PreferenceStore, userId: string, record: CelebrationRecord): Promise<void> {
  const ids = record.ids.slice(-maxRemembered);
  return store.set(keyFor(userId), JSON.stringify({ baseline: record.baseline, ids }));
}

export type Completion = { id: string; completedAt: string | null | undefined };

export function createCelebratedChallenges(store: PreferenceStore = createAsyncPreferenceStore()) {
  return {
    /** Starts the record for this user on this device when there is none; completions before now are never celebrated. */
    seed: (userId: string, now: Date = new Date()) =>
      serialized(async () => {
        if (await load(store, userId)) return;
        await save(store, userId, { baseline: now.toISOString(), ids: [] });
      }),

    /** Remembers completions the viewer has seen (the check-in result shows them). */
    markSeen: (userId: string, ids: readonly string[], now: Date = new Date()) =>
      serialized(async () => {
        if (ids.length === 0) return;
        const record = (await load(store, userId)) ?? { baseline: now.toISOString(), ids: [] };
        const fresh = ids.filter((id) => !record.ids.includes(id));
        if (fresh.length === 0) return;
        await save(store, userId, { ...record, ids: [...record.ids, ...fresh] });
      }),

    /**
     * Returns the completions to celebrate now, in the order given, and remembers them first:
     * if the app is closed during the celebration it still never plays again. Without a record
     * (or when the stored one is unreadable) nothing is celebrated and a record starts now.
     */
    claim: (userId: string, completions: readonly Completion[], now: Date = new Date()) =>
      serialized(async () => {
        const record = await load(store, userId);
        if (!record) {
          await save(store, userId, { baseline: now.toISOString(), ids: [] });
          return [] as string[];
        }
        const baseline = new Date(record.baseline).getTime();
        const claimed = completions
          .filter(
            (item) =>
              !record.ids.includes(item.id) &&
              item.completedAt &&
              new Date(item.completedAt).getTime() >= baseline,
          )
          .map((item) => item.id);
        if (claimed.length > 0)
          await save(store, userId, { ...record, ids: [...record.ids, ...claimed] });
        return claimed;
      }),
  };
}

/** The app's own record on the device (AsyncStorage). */
export const celebratedChallenges = createCelebratedChallenges();

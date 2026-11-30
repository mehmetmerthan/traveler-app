import { createAsyncPreferenceStore, type PreferenceStore } from '@/lib/storage/preferences';

/**
 * The device's memory of which achievements the viewer has already been shown (D-079). One record
 * per user and kind: `baseline` is when this device first took part for that user, `ids` the items
 * already celebrated or seen elsewhere. An item is celebrated outside its own flow only when it is
 * newer than the baseline and not in `ids`, so an old account on a new device does not replay its
 * history, and nothing plays twice.
 */
type LedgerRecord = { baseline: string; ids: string[] };

/** Enough for years of items; the oldest ids fall out first. */
const maxRemembered = 200;

let queue: Promise<unknown> = Promise.resolve();

/** Read-modify-write steps run one after another, so two screens can never overwrite each other. */
function serialized<T>(step: () => Promise<T>): Promise<T> {
  const next = queue.then(step, step);
  queue = next.catch(() => undefined);
  return next;
}

/** One achievement with the time it was reached (`null` when unknown: never celebrated). */
export type Achievement = { id: string; achievedAt: string | null | undefined };

/** @param keyPrefix storage key prefix; the user id is appended. */
export function createCelebrationLedger(
  keyPrefix: string,
  store: PreferenceStore = createAsyncPreferenceStore(),
) {
  const keyFor = (userId: string) => `${keyPrefix}.${userId}`;

  async function load(userId: string): Promise<LedgerRecord | null> {
    try {
      const raw = await store.get(keyFor(userId));
      if (!raw) return null;
      const parsed = JSON.parse(raw) as Partial<LedgerRecord>;
      if (typeof parsed.baseline !== 'string' || !Array.isArray(parsed.ids)) return null;
      return { baseline: parsed.baseline, ids: parsed.ids.filter((id) => typeof id === 'string') };
    } catch {
      return null;
    }
  }

  function save(userId: string, record: LedgerRecord): Promise<void> {
    const ids = record.ids.slice(-maxRemembered);
    return store.set(keyFor(userId), JSON.stringify({ baseline: record.baseline, ids }));
  }

  return {
    /** Starts the record for this user on this device when there is none; earlier items are never celebrated. */
    seed: (userId: string, now: Date = new Date()) =>
      serialized(async () => {
        if (await load(userId)) return;
        await save(userId, { baseline: now.toISOString(), ids: [] });
      }),

    /** Remembers items the viewer has seen elsewhere. */
    markSeen: (userId: string, ids: readonly string[], now: Date = new Date()) =>
      serialized(async () => {
        if (ids.length === 0) return;
        const record = (await load(userId)) ?? { baseline: now.toISOString(), ids: [] };
        const fresh = ids.filter((id) => !record.ids.includes(id));
        if (fresh.length === 0) return;
        await save(userId, { ...record, ids: [...record.ids, ...fresh] });
      }),

    /**
     * Returns the items to celebrate now, in the order given, and remembers them first: if the
     * app is closed during the celebration it still never plays again. Without a record (or when
     * the stored one is unreadable) nothing is celebrated and a record starts now.
     */
    claim: (userId: string, items: readonly Achievement[], now: Date = new Date()) =>
      serialized(async () => {
        const record = await load(userId);
        if (!record) {
          await save(userId, { baseline: now.toISOString(), ids: [] });
          return [] as string[];
        }
        const baseline = new Date(record.baseline).getTime();
        const claimed = items
          .filter(
            (item) =>
              !record.ids.includes(item.id) &&
              item.achievedAt &&
              new Date(item.achievedAt).getTime() >= baseline,
          )
          .map((item) => item.id);
        if (claimed.length > 0) await save(userId, { ...record, ids: [...record.ids, ...claimed] });
        return claimed;
      }),
  };
}

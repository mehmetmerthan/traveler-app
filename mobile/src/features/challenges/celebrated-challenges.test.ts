import { createMemoryPreferenceStore } from '@/lib/storage/preferences';

import { createCelebratedBadges } from '@/features/badges/celebrated-badges';

import { createCelebratedChallenges } from './celebrated-challenges';

const key = (userId: string) => `gezgin.celebratedChallenges.${userId}`;
const day = (d: number) => new Date(Date.UTC(2026, 10, d)).toISOString();

describe('celebrated challenges record', () => {
  it('celebrates nothing and starts a record when none exists', async () => {
    const store = createMemoryPreferenceStore();
    const record = createCelebratedChallenges(store);
    const claimed = await record.claim(
      'u1',
      [{ id: 'a', completedAt: day(20) }],
      new Date(day(25)),
    );
    expect(claimed).toEqual([]);
    expect(JSON.parse((await store.get(key('u1')))!)).toEqual({ baseline: day(25), ids: [] });
  });

  it('claims completions newer than the baseline once, in the order given', async () => {
    const store = createMemoryPreferenceStore();
    const record = createCelebratedChallenges(store);
    await record.seed('u1', new Date(day(10)));
    const list = [
      { id: 'new-2', completedAt: day(22) },
      { id: 'new-1', completedAt: day(15) },
      { id: 'old', completedAt: day(5) },
      { id: 'undated', completedAt: null },
    ];
    expect(await record.claim('u1', list)).toEqual(['new-2', 'new-1']);
    expect(await record.claim('u1', list)).toEqual([]);
  });

  it('does not claim what the check-in result already showed', async () => {
    const record = createCelebratedChallenges(createMemoryPreferenceStore());
    await record.seed('u1', new Date(day(10)));
    await record.markSeen('u1', ['seen']);
    const claimed = await record.claim('u1', [
      { id: 'seen', completedAt: day(20) },
      { id: 'fresh', completedAt: day(21) },
    ]);
    expect(claimed).toEqual(['fresh']);
  });

  it('keeps one record per user', async () => {
    const record = createCelebratedChallenges(createMemoryPreferenceStore());
    await record.seed('u1', new Date(day(10)));
    await record.seed('u2', new Date(day(10)));
    await record.markSeen('u1', ['x']);
    expect(await record.claim('u2', [{ id: 'x', completedAt: day(20) }])).toEqual(['x']);
  });

  it('seeding twice keeps the first baseline', async () => {
    const store = createMemoryPreferenceStore();
    const record = createCelebratedChallenges(store);
    await record.seed('u1', new Date(day(10)));
    await record.seed('u1', new Date(day(20)));
    expect(JSON.parse((await store.get(key('u1')))!).baseline).toBe(day(10));
  });

  it('two claims at once give each completion to exactly one of them', async () => {
    const record = createCelebratedChallenges(createMemoryPreferenceStore());
    await record.seed('u1', new Date(day(10)));
    const list = [{ id: 'a', completedAt: day(20) }];
    const [first, second] = await Promise.all([record.claim('u1', list), record.claim('u1', list)]);
    expect([...first, ...second]).toEqual(['a']);
  });

  it('treats an unreadable record as missing and never celebrates from it', async () => {
    const store = createMemoryPreferenceStore({ [key('u1')]: '{not json' });
    const record = createCelebratedChallenges(store);
    expect(
      await record.claim('u1', [{ id: 'a', completedAt: day(20) }], new Date(day(25))),
    ).toEqual([]);
  });

  it('remembers only the most recent ids', async () => {
    const store = createMemoryPreferenceStore();
    const record = createCelebratedChallenges(store);
    await record.seed('u1', new Date(day(10)));
    await record.markSeen(
      'u1',
      Array.from({ length: 250 }, (_, index) => `id-${index}`),
    );
    const { ids } = JSON.parse((await store.get(key('u1')))!);
    expect(ids).toHaveLength(200);
    expect(ids[199]).toBe('id-249');
  });
});

describe('the badge and challenge ledgers', () => {
  it('never share records for the same user', async () => {
    const store = createMemoryPreferenceStore();
    const challenges = createCelebratedChallenges(store);
    const badges = createCelebratedBadges(store);
    await challenges.seed('u1', new Date(day(10)));
    await badges.seed('u1', new Date(day(10)));

    expect(await challenges.claim('u1', [{ id: 'same', completedAt: day(20) }])).toEqual(['same']);
    // The same id and time in the badge ledger is still new there.
    expect(await badges.claim('u1', [{ id: 'same', earnedAt: day(20) }])).toEqual(['same']);
    expect(await store.get('gezgin.celebratedBadges.u1')).toBeTruthy();
    expect(await store.get('gezgin.celebratedChallenges.u1')).toBeTruthy();
    expect(await challenges.claim('u1', [{ id: 'same', completedAt: day(20) }])).toEqual([]);
    expect(await badges.claim('u1', [{ id: 'same', earnedAt: day(20) }])).toEqual([]);
  });
});

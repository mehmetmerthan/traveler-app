import { badgeArtFor, groupByGroup, monthLabel, progressPercent } from './badge-presentation';

describe('badge presentation', () => {
  it('maps the server state to an art state', () => {
    expect(badgeArtFor({ isEarned: true, progress: { current: 10, target: 10 } })).toEqual({
      state: 'earned',
      fraction: 1,
    });
    expect(badgeArtFor({ isEarned: false, progress: { current: 3, target: 10 } })).toEqual({
      state: 'inProgress',
      fraction: 0.3,
    });
    expect(badgeArtFor({ isEarned: false, progress: { current: 0, target: 1 } }).state).toBe(
      'locked',
    );
    expect(badgeArtFor({ isEarned: false, progress: null }).state).toBe('locked');
  });

  it('computes whole percents and guards a zero target', () => {
    expect(progressPercent({ current: 1, target: 3 })).toBe(33);
    expect(progressPercent({ current: 5, target: 0 })).toBe(0);
    expect(progressPercent(null)).toBe(0);
  });

  it('labels a month in both languages and falls back to the raw value', () => {
    expect(monthLabel('2026-11', 'en')).toMatch(/Nov/);
    expect(monthLabel('2026-11', 'en')).toMatch(/2026/);
    expect(monthLabel(null, 'en')).toBeUndefined();
    expect(monthLabel('soon', 'tr')).toBe('soon');
  });

  it('groups consecutive rows by group in the given order', () => {
    const rows = [
      { badge: { group: 'LANDMARK' }, n: 1 },
      { badge: { group: 'LANDMARK' }, n: 2 },
      { badge: { group: 'CITY' }, n: 3 },
    ];
    expect(groupByGroup(rows).map((g) => [g.group, g.items.length])).toEqual([
      ['LANDMARK', 2],
      ['CITY', 1],
    ]);
  });
});

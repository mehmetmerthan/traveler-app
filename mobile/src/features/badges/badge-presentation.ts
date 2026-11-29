import type { BadgeArtState } from '@/ui';

/** The state fields every badge row and detail carries. */
export type BadgeStateFields = {
  isEarned: boolean;
  progress?: { current: number; target: number } | null;
};

/**
 * How a badge is drawn from what the server says about it: earned, in progress (some of the
 * target reached) or locked. `fraction` is the server's `current` over `target` for the ring; it
 * is a presentation of the two numbers, never a rule.
 */
export function badgeArtFor(item: BadgeStateFields): { state: BadgeArtState; fraction: number } {
  if (item.isEarned) return { state: 'earned', fraction: 1 };
  const progress = item.progress;
  if (progress && progress.target > 0 && progress.current > 0) {
    return { state: 'inProgress', fraction: Math.min(1, progress.current / progress.target) };
  }
  return { state: 'locked', fraction: 0 };
}

/** Whole percent of a progress pair, 0 to 100. */
export function progressPercent(progress: { current: number; target: number } | null | undefined) {
  if (!progress || progress.target <= 0) return 0;
  return Math.round(Math.min(1, Math.max(0, progress.current / progress.target)) * 100);
}

/**
 * "Nov 2026" or "Kas 2026" for a server month ('YYYY-MM'). Falls back to the raw value when the
 * runtime has no `Intl.DateTimeFormat` data or the value is not a month.
 */
export function monthLabel(
  month: string | null | undefined,
  lang: 'tr' | 'en',
): string | undefined {
  if (!month) return undefined;
  const match = /^(\d{4})-(\d{2})$/.exec(month);
  if (!match) return month;
  const date = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, 1));
  try {
    return new Intl.DateTimeFormat(lang === 'tr' ? 'tr-TR' : 'en-US', {
      month: 'short',
      year: 'numeric',
      timeZone: 'UTC',
    }).format(date);
  } catch {
    return month;
  }
}

/** The groups of the collection in the order the server sends them, each with its rows. */
export function groupByGroup<T extends { badge: { group: string } }>(rows: readonly T[]) {
  const groups: { group: string; items: T[] }[] = [];
  for (const row of rows) {
    const last = groups[groups.length - 1];
    if (last && last.group === row.badge.group) last.items.push(row);
    else groups.push({ group: row.badge.group, items: [row] });
  }
  return groups;
}

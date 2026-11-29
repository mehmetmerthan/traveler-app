import { resolveBadgeArt, type ResolvedBadgeArt } from './catalog';

export type BadgeArtState = 'earned' | 'locked' | 'inProgress';
export type BadgeArtSize = 'sm' | 'md' | 'lg' | 'xl';

export type BadgeArtInput = {
  artworkKey: string | null | undefined;
  group?: string | null;
  tier?: string | null;
  state?: BadgeArtState;
  /** Progress from 0 to 1 for the `inProgress` state; clamped. */
  progress?: number;
};

/** What a badge looks like, decided without drawing anything (so tests can read it). */
export type BadgeArtSpec = {
  resolved: ResolvedBadgeArt;
  state: BadgeArtState;
  /** SPECIAL tier: accent ring and the sparkle mark. Never for monthly winner medals. */
  special: boolean;
  /** 0 to 1; 0 unless the state is `inProgress`. */
  progress: number;
  /** True when the art shows the lock mark (locked state). */
  showsLock: boolean;
  /** True when the art shows the progress ring (in-progress state). */
  showsProgressRing: boolean;
  /** Medal colors of a monthly winner badge: rank 1 to 3, or null for other badges. */
  rank: 1 | 2 | 3 | null;
  /** True when the key is unknown and a neutral drawing is used. */
  isFallback: boolean;
};

export function clampProgress(value: number | undefined): number {
  if (value === undefined || Number.isNaN(value)) return 0;
  return Math.min(1, Math.max(0, value));
}

export function describeBadgeArt(input: BadgeArtInput): BadgeArtSpec {
  const resolved = resolveBadgeArt(input.artworkKey, input.group);
  const state = input.state ?? 'earned';
  const isMonthly =
    resolved.kind === 'monthly' || (resolved.kind === 'fallback' && resolved.group === 'MONTHLY');
  return {
    resolved,
    state,
    special: input.tier === 'SPECIAL' && !isMonthly,
    progress: state === 'inProgress' ? clampProgress(input.progress) : 0,
    showsLock: state === 'locked',
    showsProgressRing: state === 'inProgress',
    rank: resolved.kind === 'monthly' ? resolved.rank : null,
    isFallback:
      resolved.kind === 'fallback' || (resolved.kind === 'hometown' && resolved.province === null),
  };
}

import { fallbackGlyphs, glyphs, type GlyphKey, type GlyphPart } from './glyphs';
import { provinceNames } from './provinces';

export type BadgeArtGroup = 'LANDMARK' | 'CITY' | 'ACHIEVEMENT' | 'MONTHLY';

/** The collection badges by artwork key: group of each key, in catalog order (SEED_CATALOG 3). */
export const collectionArtworkKeys = Object.keys(glyphs) as GlyphKey[];

const groupOfPrefix: Record<string, BadgeArtGroup> = {
  lm: 'LANDMARK',
  city: 'CITY',
  ach: 'ACHIEVEMENT',
};

/** Monthly winner badges outside the collection (SEED_CATALOG 3.4) and their rank. */
export const monthlyRanks = {
  'monthly-champion': 1,
  'monthly-second': 2,
  'monthly-third': 3,
} as const;

export type MonthlyKey = keyof typeof monthlyRanks;

export const monthlyArtworkKeys = Object.keys(monthlyRanks) as MonthlyKey[];

export const hometownKeyPrefix = 'hometown-';

/** `hometown-<plate code>` for a province code. */
export const hometownArtworkKey = (code: string): string => `${hometownKeyPrefix}${code}`;

export const knownGroups: readonly BadgeArtGroup[] = ['LANDMARK', 'CITY', 'ACHIEVEMENT', 'MONTHLY'];

export type ResolvedBadgeArt =
  /** A collection badge with its own glyph. */
  | { kind: 'glyph'; id: string; group: BadgeArtGroup; parts: readonly GlyphPart[] }
  /** A monthly winner badge: rank 1 to 3. */
  | { kind: 'monthly'; id: string; group: 'MONTHLY'; rank: 1 | 2 | 3 }
  /** A hometown badge; `province` is null for a plate code the app does not list. */
  | { kind: 'hometown'; id: string; code: string; province: string | null }
  /** A key the app does not know: a neutral drawing of the badge's group. */
  | { kind: 'fallback'; id: string; group: BadgeArtGroup; parts: readonly GlyphPart[] };

function asGroup(group: string | null | undefined): BadgeArtGroup {
  return knownGroups.includes(group as BadgeArtGroup) ? (group as BadgeArtGroup) : 'ACHIEVEMENT';
}

/**
 * Decides what is drawn for a badge. The key is the badge code in lowercase with `_` replaced
 * by `-` (API_CONTRACT 11); anything the app does not recognise (an admin-created badge,
 * ADM-9, or a key from a newer server) becomes the neutral drawing of its group.
 */
export function resolveBadgeArt(
  artworkKey: string | null | undefined,
  group?: string | null,
): ResolvedBadgeArt {
  const key = (artworkKey ?? '').trim().toLowerCase();

  if (key.startsWith(hometownKeyPrefix)) {
    const code = key.slice(hometownKeyPrefix.length);
    const known = Object.hasOwn(provinceNames, code);
    return {
      kind: 'hometown',
      id: known ? key : 'fallback-hometown',
      code,
      province: known ? provinceNames[code]! : null,
    };
  }
  if (Object.hasOwn(monthlyRanks, key)) {
    return {
      kind: 'monthly',
      id: key,
      group: 'MONTHLY',
      rank: monthlyRanks[key as MonthlyKey],
    };
  }
  if (Object.hasOwn(glyphs, key)) {
    const prefix = key.split('-')[0]!;
    return {
      kind: 'glyph',
      id: key,
      group: groupOfPrefix[prefix] ?? asGroup(group),
      parts: glyphs[key as GlyphKey],
    };
  }
  const fallbackGroup = asGroup(group);
  return {
    kind: 'fallback',
    id: `fallback-${fallbackGroup.toLowerCase()}`,
    group: fallbackGroup,
    parts: fallbackGlyphs[fallbackGroup],
  };
}

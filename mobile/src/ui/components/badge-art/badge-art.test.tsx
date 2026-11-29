import fs from 'node:fs';
import path from 'node:path';

import { screen } from '@testing-library/react-native';
import { processColor, StyleSheet } from 'react-native';

import { colors, contrastPairs, contrastRatio, lightTheme } from '../../theme';
import { renderUi } from '../test-utils';
import { BadgeArt } from './badge-art';
import { describeBadgeArt } from './badge-art-model';
import {
  collectionArtworkKeys,
  hometownArtworkKey,
  monthlyArtworkKeys,
  resolveBadgeArt,
} from './catalog';
import { pathArgumentCounts } from './geometry';
import { fallbackGlyphs, glyphs, laurel, type GlyphPart } from './glyphs';
import { provinceNames } from './provinces';

const catalog = fs.readFileSync(
  path.resolve(__dirname, '../../../../../docs/product/SEED_CATALOG.md'),
  'utf8',
);

/** The text between a heading that contains `start` and the next heading of the same level. */
function section(start: string): string {
  const lines = catalog.split(/\r?\n/);
  const from = lines.findIndex((line) => /^#{2,3} /.test(line) && line.includes(start));
  if (from === -1) throw new Error(`Heading not found in SEED_CATALOG.md: ${start}`);
  const level = lines[from]!.match(/^#+/)![0].length;
  const out: string[] = [];
  for (const line of lines.slice(from + 1)) {
    const heading = line.match(/^(#+) /);
    if (heading && heading[1]!.length <= level) break;
    out.push(line);
  }
  return out.join('\n');
}

/** Badge codes in the first column of a table, as artwork keys (lowercase, `_` to `-`). */
function artworkKeysOf(text: string, prefix: string): string[] {
  return [...text.matchAll(new RegExp(`\\|\\s*\`(${prefix}_[A-Z_]+)\``, 'g'))].map((match) =>
    match[1]!.toLowerCase().replaceAll('_', '-'),
  );
}

const seeded = {
  landmark: artworkKeysOf(section('3.1 Landmark badges'), 'LM'),
  city: artworkKeysOf(section('3.2 City badges'), 'CITY'),
  achievement: artworkKeysOf(section('3.3 Achievement badges'), 'ACH'),
  monthly: artworkKeysOf(section('3.4 Monthly winner badges'), 'MONTHLY'),
};

const provinceRows = section('4. Turkish provinces')
  .split(/\r?\n/)
  .filter((line) => line.startsWith('|'))
  .join(' ');

const seededProvinces = [...provinceRows.matchAll(/(\d{2}) ([^\s|]+)/g)].map(
  (match) => [match[1]!, match[2]!] as const,
);

function parts(): [string, readonly GlyphPart[]][] {
  return [...Object.entries(glyphs), ...Object.entries(fallbackGlyphs), ['laurel', laurel]] as [
    string,
    readonly GlyphPart[],
  ][];
}

/** The drawn tree of the last render, as text (props included). */
function drawn(): string {
  return JSON.stringify(screen.toJSON());
}

/** How a color appears in the drawn tree (React Native turns hex strings into numbers). */
function paint(hex: string): string {
  return `"payload":${String(processColor(hex))}`;
}

/** The dotted track of the progress ring, and its solid arc (stroke width 5). */
const RING = '"strokeDasharray":["1","6"]';
const ARC = '"strokeWidth":5';

describe('SEED_CATALOG coverage', () => {
  it('reads the documented counts: 25 landmarks, 12 cities, 13 achievements, 3 monthly, 81 provinces', async () => {
    expect(seeded.landmark).toHaveLength(25);
    expect(seeded.city).toHaveLength(12);
    expect(seeded.achievement).toHaveLength(13);
    expect(seeded.monthly).toHaveLength(3);
    expect(seededProvinces).toHaveLength(81);
  });

  it('has a glyph for every seeded collection key and no glyph without a seeded badge', async () => {
    const all = [...seeded.landmark, ...seeded.city, ...seeded.achievement];
    expect([...collectionArtworkKeys].sort()).toEqual([...all].sort());
    expect(collectionArtworkKeys).toHaveLength(50);
  });

  it('covers the monthly winner keys of the catalog', async () => {
    expect([...monthlyArtworkKeys].sort()).toEqual([...seeded.monthly].sort());
  });

  it('lists the provinces with the names of the catalog', async () => {
    expect(Object.fromEntries(seededProvinces)).toEqual(provinceNames);
  });

  it.each([
    ['landmark', 'LANDMARK'],
    ['city', 'CITY'],
    ['achievement', 'ACHIEVEMENT'],
  ] as const)('resolves every %s key to its own glyph and group', (name, group) => {
    for (const key of seeded[name]) {
      const resolved = resolveBadgeArt(key, group);
      expect({ key, kind: resolved.kind }).toEqual({ key, kind: 'glyph' });
      expect(resolved.kind === 'glyph' && resolved.group).toBe(group);
    }
  });

  it('resolves every province code to a hometown badge with a province', async () => {
    for (const [code, name] of seededProvinces) {
      const resolved = resolveBadgeArt(hometownArtworkKey(code), null);
      expect(resolved).toMatchObject({ kind: 'hometown', code, province: name });
    }
  });
});

describe('glyph drawings', () => {
  const commandPattern = /[MmLlHhVvCcSsQqTtAaZz]|-?\d*\.?\d+/g;

  function checkPath(d: string): string | null {
    const tokens = d.match(commandPattern) ?? [];
    if (tokens.join('').length < d.replace(/\s|,/g, '').length) return 'unknown characters';
    let index = 0;
    if (!/^[Mm]$/.test(tokens[0] ?? '')) return 'does not start with a move';
    while (index < tokens.length) {
      const command = tokens[index]!;
      if (!/^[A-Za-z]$/.test(command)) return `number without a command near ${command}`;
      const count = pathArgumentCounts[command.toUpperCase()]!;
      index += 1;
      let groups = 0;
      do {
        for (let argument = 0; argument < count; argument += 1) {
          const token = tokens[index + argument];
          if (token === undefined || /^[A-Za-z]$/.test(token)) {
            return groups === 0 && count > 0 ? `${command} lacks arguments` : null;
          }
          if (Number.isNaN(Number(token))) return `bad number ${token}`;
        }
        if (count > 0) {
          index += count;
          groups += 1;
        }
      } while (count > 0 && index < tokens.length && !/^[A-Za-z]$/.test(tokens[index]!));
    }
    return null;
  }

  it.each(parts())('%s is made of valid SVG paths', async (_name, list) => {
    expect(list.length).toBeGreaterThan(0);
    for (const part of list)
      expect({ d: part.d, error: checkPath(part.d) }).toEqual({ d: part.d, error: null });
  });

  it('gives every collection badge a distinct drawing', async () => {
    const signatures = Object.values(glyphs).map((list) => list.map((part) => part.d).join('|'));
    expect(new Set(signatures).size).toBe(signatures.length);
  });

  it('keeps small glyphs readable: every glyph has an ink or accent fill', async () => {
    for (const [, list] of parts()) {
      expect(list.some((part) => part.role === 'ink' || part.role === 'accent')).toBe(true);
    }
  });
});

describe('BadgeArt rendering', () => {
  it('renders all 50 collection keys without falling back', async () => {
    for (const [name, group] of [
      ['landmark', 'LANDMARK'],
      ['city', 'CITY'],
      ['achievement', 'ACHIEVEMENT'],
    ] as const) {
      for (const key of seeded[name]) {
        const { unmount } = await renderUi(
          <BadgeArt artworkKey={key} group={group} tier="STANDARD" />,
        );
        expect(screen.getByTestId(`badge-art-${key}`)).toBeTruthy();
        expect(describeBadgeArt({ artworkKey: key, group }).isFallback).toBe(false);
        await unmount();
      }
    }
  });

  it('renders the three monthly winner keys as medals', async () => {
    for (const key of seeded.monthly) {
      const { unmount } = await renderUi(
        <BadgeArt artworkKey={key} group="MONTHLY" tier="STANDARD" />,
      );
      expect(screen.getByTestId(`badge-art-${key}`)).toBeTruthy();
      expect(describeBadgeArt({ artworkKey: key, group: 'MONTHLY' }).isFallback).toBe(false);
      await unmount();
    }
  });

  it('renders the hometown badge of all 81 provinces without falling back', async () => {
    for (const [code, name] of seededProvinces) {
      const key = hometownArtworkKey(code);
      const { unmount } = await renderUi(<BadgeArt artworkKey={key} />);
      const node = screen.getByTestId(`badge-art-${key}`);
      expect(node.props.accessibilityLabel).toBe(`Hometown badge: ${name}, earned`);
      expect(describeBadgeArt({ artworkKey: key }).isFallback).toBe(false);
      await unmount();
    }
  });

  it.each([
    ['an admin-created key', 'cs-summer-2027', 'LANDMARK', 'fallback-landmark'],
    ['an old key format', 'landmark-galata', 'CITY', 'fallback-city'],
    ['an unknown achievement', 'ach-time-traveler', 'ACHIEVEMENT', 'fallback-achievement'],
    ['an unknown monthly badge', 'monthly-fourth', 'MONTHLY', 'fallback-monthly'],
    ['an unknown group', 'whatever', 'SOMETHING_NEW', 'fallback-achievement'],
    ['an empty key', '', 'CITY', 'fallback-city'],
    ['a missing key', null, 'LANDMARK', 'fallback-landmark'],
  ] as const)('falls back to a group drawing for %s', async (_name, key, group, id) => {
    await renderUi(<BadgeArt artworkKey={key} group={group} tier="SPECIAL" name="New badge" />);
    const node = screen.getByTestId(`badge-art-${id}`);
    expect(node.props.accessibilityLabel).toBe('New badge, earned');
    expect(describeBadgeArt({ artworkKey: key, group }).isFallback).toBe(true);
  });

  it('falls back for a plate code that is not listed and still labels it', async () => {
    await renderUi(<BadgeArt artworkKey="hometown-99" />);
    const node = screen.getByTestId('badge-art-fallback-hometown');
    expect(node.props.accessibilityLabel).toBe('Hometown badge, earned');
    expect(describeBadgeArt({ artworkKey: 'hometown-99' }).isFallback).toBe(true);
  });

  it('ignores case and surrounding spaces in the key', async () => {
    expect(resolveBadgeArt(' LM-Topkapi ', 'LANDMARK')).toMatchObject({
      kind: 'glyph',
      id: 'lm-topkapi',
    });
  });

  it('lets the key decide the group of a known badge', async () => {
    expect(resolveBadgeArt('city-bursa', 'LANDMARK')).toMatchObject({ group: 'CITY' });
  });
});

describe('BadgeArt states', () => {
  it('describes an earned badge with no lock and no ring', async () => {
    const spec = describeBadgeArt({ artworkKey: 'lm-galata', group: 'LANDMARK', tier: 'STANDARD' });
    expect(spec).toMatchObject({
      state: 'earned',
      showsLock: false,
      showsProgressRing: false,
      progress: 0,
      special: false,
      rank: null,
    });
  });

  it('describes a locked badge with the lock mark and no progress ring', async () => {
    const spec = describeBadgeArt({ artworkKey: 'lm-galata', state: 'locked', progress: 0.5 });
    expect(spec).toMatchObject({ showsLock: true, showsProgressRing: false, progress: 0 });
  });

  it('describes an in-progress badge with a progress ring and no lock, clamped to 0..1', async () => {
    expect(
      describeBadgeArt({ artworkKey: 'ach-new-traveler', state: 'inProgress', progress: 0.4 }),
    ).toMatchObject({ showsLock: false, showsProgressRing: true, progress: 0.4 });
    expect(describeBadgeArt({ artworkKey: 'x', state: 'inProgress', progress: 4 }).progress).toBe(
      1,
    );
    expect(describeBadgeArt({ artworkKey: 'x', state: 'inProgress', progress: -1 }).progress).toBe(
      0,
    );
    expect(describeBadgeArt({ artworkKey: 'x', state: 'inProgress' }).progress).toBe(0);
    expect(
      describeBadgeArt({ artworkKey: 'x', state: 'inProgress', progress: Number.NaN }).progress,
    ).toBe(0);
  });

  it('marks SPECIAL badges and never a monthly winner medal', async () => {
    expect(describeBadgeArt({ artworkKey: 'ach-master-traveler', tier: 'SPECIAL' }).special).toBe(
      true,
    );
    expect(describeBadgeArt({ artworkKey: 'ach-master-traveler', tier: 'STANDARD' }).special).toBe(
      false,
    );
    expect(describeBadgeArt({ artworkKey: 'monthly-champion', tier: 'SPECIAL' }).special).toBe(
      false,
    );
    expect(
      describeBadgeArt({ artworkKey: 'monthly-nope', group: 'MONTHLY', tier: 'SPECIAL' }).special,
    ).toBe(false);
  });

  it('gives monthly winner badges their rank styling', async () => {
    expect(describeBadgeArt({ artworkKey: 'monthly-champion' }).rank).toBe(1);
    expect(describeBadgeArt({ artworkKey: 'monthly-second' }).rank).toBe(2);
    expect(describeBadgeArt({ artworkKey: 'monthly-third' }).rank).toBe(3);
    expect(describeBadgeArt({ artworkKey: 'lm-galata' }).rank).toBeNull();
  });

  it('tells state and name to screen readers, with progress as a value', async () => {
    const { rerender } = await renderUi(
      <BadgeArt artworkKey="lm-galata" group="LANDMARK" name="Galata Tower" />,
    );
    const label = () => screen.getByTestId('badge-art-lm-galata').props.accessibilityLabel;
    expect(label()).toBe('Galata Tower, earned');
    expect(screen.getByTestId('badge-art-lm-galata').props.accessibilityRole).toBe('image');

    await rerender(
      <BadgeArt artworkKey="lm-galata" group="LANDMARK" name="Galata Tower" state="locked" />,
    );
    expect(label()).toBe('Galata Tower, locked');

    await rerender(
      <BadgeArt
        artworkKey="lm-galata"
        group="LANDMARK"
        name="Galata Tower"
        state="inProgress"
        progress={0.456}
      />,
    );
    expect(label()).toBe('Galata Tower, 46 percent complete');
    expect(screen.getByTestId('badge-art-lm-galata').props.accessibilityValue).toEqual({
      min: 0,
      max: 100,
      now: 46,
    });
  });

  it('can be hidden from assistive technology when a parent describes the badge', async () => {
    await renderUi(<BadgeArt artworkKey="lm-galata" name="Galata Tower" decorative />);
    const node = screen.getByTestId('badge-art-lm-galata', { includeHiddenElements: true });
    expect(node.props.accessible).toBe(false);
    expect(node.props.accessibilityLabel).toBeUndefined();
    expect(node.props.importantForAccessibility).toBe('no-hide-descendants');
  });

  it('names the group when no name is given', async () => {
    await renderUi(<BadgeArt artworkKey="city-bursa" state="locked" />);
    expect(screen.getByTestId('badge-art-city-bursa').props.accessibilityLabel).toBe(
      'City badge, locked',
    );
  });

  it('draws sizes from the avatar tokens, and the celebration size at twice the detail size', async () => {
    const side = async (size: 'sm' | 'md' | 'lg' | 'xl') => {
      const { unmount } = await renderUi(<BadgeArt artworkKey="lm-galata" size={size} />);
      const style = StyleSheet.flatten(screen.getByTestId('badge-art-lm-galata').props.style);
      await unmount();
      return style.width;
    };
    expect(await side('sm')).toBe(lightTheme.sizes.avatarMd);
    expect(await side('md')).toBe(lightTheme.sizes.avatarLg);
    expect(await side('lg')).toBe(lightTheme.sizes.avatarXl);
    expect(await side('xl')).toBe(lightTheme.sizes.avatarXl * 2);
  });

  it('prints the month label on a monthly medal from size md up, not at the list size', async () => {
    const { unmount } = await renderUi(
      <BadgeArt artworkKey="monthly-champion" monthLabel="Nov 2026" size="lg" />,
    );
    expect(drawn()).toContain('Nov 2026');
    await unmount();
    await renderUi(<BadgeArt artworkKey="monthly-champion" monthLabel="Nov 2026" size="sm" />);
    expect(drawn()).not.toContain('Nov 2026');
  });

  it('draws rank colors only on monthly winner medals, always inside the ink ring', async () => {
    const gold = await renderUi(<BadgeArt artworkKey="monthly-champion" />);
    expect(drawn()).toContain(paint(colors.gold));
    expect(drawn()).toContain(paint(colors.onRank));
    await gold.unmount();
    const city = await renderUi(<BadgeArt artworkKey="city-bursa" />);
    expect(drawn()).not.toContain(paint(colors.gold));
    await city.unmount();
  });

  it('draws the three states differently without relying on color: dashes, padlock and ring', async () => {
    const earned = await renderUi(<BadgeArt artworkKey="lm-galata" />);
    const earnedDrawing = drawn();
    expect(earnedDrawing).not.toContain(paint(colors.lockedIcon));
    expect(earnedDrawing).not.toContain(RING);
    expect(earnedDrawing).not.toContain(ARC);
    await earned.unmount();

    const locked = await renderUi(<BadgeArt artworkKey="lm-galata" state="locked" />);
    const lockedDrawing = drawn();
    expect(lockedDrawing).toContain(paint(colors.lockedIcon));
    expect(lockedDrawing).toContain('"7","5"');
    await locked.unmount();

    const progress = await renderUi(
      <BadgeArt artworkKey="lm-galata" state="inProgress" progress={0.5} />,
    );
    const progressDrawing = drawn();
    expect(progressDrawing).toContain(RING);
    expect(progressDrawing).toContain(ARC);
    expect(progressDrawing).not.toContain('"7","5"');
    await progress.unmount();

    expect(new Set([earnedDrawing, lockedDrawing, progressDrawing]).size).toBe(3);
  });

  it('shows no progress arc at zero progress and a longer one at higher progress', async () => {
    const arc = async (value: number) => {
      const { unmount } = await renderUi(
        <BadgeArt artworkKey="lm-galata" state="inProgress" progress={value} />,
      );
      const drawing = drawn();
      await unmount();
      return drawing;
    };
    expect(await arc(0)).not.toContain(ARC);
    expect(await arc(0.25)).not.toEqual(await arc(0.75));
  });

  it('marks a SPECIAL badge with the sparkle in every state', async () => {
    const plain = await renderUi(<BadgeArt artworkKey="ach-master-traveler" tier="STANDARD" />);
    const plainDrawing = drawn();
    await plain.unmount();
    for (const state of ['earned', 'locked', 'inProgress'] as const) {
      const standard = await renderUi(
        <BadgeArt artworkKey="ach-master-traveler" tier="STANDARD" state={state} progress={0.5} />,
      );
      const standardDrawing = drawn();
      await standard.unmount();
      const special = await renderUi(
        <BadgeArt artworkKey="ach-master-traveler" tier="SPECIAL" state={state} progress={0.5} />,
      );
      expect(drawn()).not.toEqual(standardDrawing);
      await special.unmount();
    }
    expect(plainDrawing.length).toBeGreaterThan(0);
  });
});

describe('badge contrast (DESIGN_SYSTEM 4.2)', () => {
  it('keeps the medal ring at 3:1 or better on cards and the background', async () => {
    expect(contrastRatio(colors.onRank, colors.surface)).toBeGreaterThanOrEqual(3);
    expect(contrastRatio(colors.onRank, colors.canvas)).toBeGreaterThanOrEqual(3);
  });

  it('shows why rank fills need the ring: they fail 3:1 against surface on their own', async () => {
    expect(contrastRatio(colors.gold, colors.surface)).toBeLessThan(3);
    expect(contrastRatio(colors.silver, colors.surface)).toBeLessThan(3);
    expect(contrastRatio(colors.bronze, colors.surface)).toBeGreaterThanOrEqual(3);
  });

  it('lists the badge pairs in the contrast table', async () => {
    const has = (fg: string, bg: string) =>
      contrastPairs.some((pair) => pair.fg === fg && pair.bg === bg && pair.min === 3);
    expect(has('onRank', 'surface')).toBe(true);
    expect(has('onRank', 'canvas')).toBe(true);
    expect(has('lockedIcon', 'surface')).toBe(true);
    expect(has('lockedIcon', 'canvas')).toBe(true);
    expect(has('accent', 'primarySoft')).toBe(true);
    expect(has('accent', 'accentSoft')).toBe(true);
    expect(has('primary', 'accentSoft')).toBe(true);
  });
});

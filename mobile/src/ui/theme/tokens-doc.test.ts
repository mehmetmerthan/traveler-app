import { tableRows } from './design-doc.test-helper';
import { durations } from './motion';
import { radii, sizes, spacing } from './layout';
import { elevation } from './elevation';
import { textVariants, textStyles, fontFamilies } from './typography';

function numberTable(heading: string): Record<string, number> {
  return Object.fromEntries(tableRows(heading).map(([name, value]) => [name, Number(value)]));
}

describe('DESIGN_SYSTEM.md agrees with the code', () => {
  it('section 6.1 spacing scale', () => {
    expect(numberTable('6.1 Spacing scale')).toEqual(spacing);
  });

  it('section 6.2 radii', () => {
    expect(numberTable('6.2 Radii')).toEqual(radii);
  });

  it('section 6.5 sizes', () => {
    expect(numberTable('6.5 Sizes and layout')).toEqual(sizes);
  });

  it('section 7.1 durations', () => {
    expect(numberTable('7.1 Durations')).toEqual(durations);
  });

  it('section 6.4 elevation values', () => {
    const documented = Object.fromEntries(
      tableRows('6.4 Elevation').map(([name, value]) => [name, value]),
    );
    expect(documented).toEqual({
      none: 'no shadow',
      low: elevation.low,
      mid: elevation.mid,
      high: elevation.high,
    });
  });

  it('section 5.2 type scale (size, line height, letter spacing)', () => {
    const documented = Object.fromEntries(
      tableRows('5.2 Type scale').map(([name, , size, lineHeight, letterSpacing]) => [
        name,
        {
          size: Number(size),
          lineHeight: Number(lineHeight),
          letterSpacing: Number(letterSpacing),
        },
      ]),
    );
    const code = Object.fromEntries(
      Object.entries(textVariants).map(([name, v]) => [
        name,
        { size: v.size, lineHeight: v.lineHeight, letterSpacing: v.letterSpacing },
      ]),
    );
    expect(documented).toEqual(code);
  });
});

describe('typography tokens', () => {
  it('never set fontWeight and always name a bundled family', () => {
    for (const style of Object.values(textStyles)) {
      expect(style).not.toHaveProperty('fontWeight');
      expect(Object.values(fontFamilies)).toContain(style.fontFamily);
    }
  });

  it('use tabular figures for every numeral variant and nowhere else', () => {
    for (const [name, style] of Object.entries(textStyles)) {
      const tabular = (style.fontVariant ?? []).includes('tabular-nums');
      expect({ name, tabular }).toEqual({ name, tabular: name.startsWith('numeral') });
    }
  });

  it('keep body line heights readable and the smallest size at 12', () => {
    expect(Math.min(...Object.values(textVariants).map((v) => v.size))).toBe(12);
    for (const v of Object.values(textVariants)) {
      expect(v.lineHeight / v.size).toBeGreaterThanOrEqual(1.08);
    }
    expect(textVariants.body.lineHeight / textVariants.body.size).toBeGreaterThanOrEqual(1.4);
  });
});

describe('size tokens', () => {
  it('guarantee 44 pt touch targets and a dominant check-in button', () => {
    expect(sizes.touchTarget).toBe(44);
    expect(sizes.buttonHeightMd).toBeGreaterThanOrEqual(sizes.touchTarget);
    expect(sizes.buttonHeightLg).toBeGreaterThanOrEqual(sizes.touchTarget);
    expect(sizes.inputHeight).toBeGreaterThanOrEqual(sizes.touchTarget);
    expect(sizes.checkInButton).toBeGreaterThan(sizes.tabBarHeight);
  });
});

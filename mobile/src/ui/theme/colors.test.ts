import {
  colors,
  compositeOver,
  contrastPairs,
  contrastRatio,
  hexAlpha,
  scrimPairs,
  type ColorToken,
} from './colors';
import { tableRows } from './design-doc.test-helper';

describe('contrast helpers', () => {
  it('matches the WCAG reference values', () => {
    expect(contrastRatio('#000000', '#FFFFFF')).toBeCloseTo(21, 5);
    expect(contrastRatio('#FFFFFF', '#FFFFFF')).toBeCloseTo(1, 5);
    // WCAG example: #767676 on white is just above 4.5:1.
    expect(contrastRatio('#767676', '#FFFFFF')).toBeGreaterThan(4.5);
    expect(contrastRatio('#777777', '#FFFFFF')).toBeLessThan(4.5);
  });
});

describe('color tokens', () => {
  it('are valid hex values', () => {
    for (const [name, value] of Object.entries(colors)) {
      expect({ name, ok: /^#[0-9A-F]{6}([0-9A-F]{2})?$/.test(value) }).toEqual({ name, ok: true });
    }
  });

  it.each(contrastPairs.map((pair) => [`${pair.fg} on ${pair.bg}`, pair] as const))(
    'meets its WCAG minimum: %s',
    (_label, pair) => {
      expect(contrastRatio(colors[pair.fg], colors[pair.bg])).toBeGreaterThanOrEqual(pair.min);
    },
  );

  it('use only the AA thresholds 4.5 and 3', () => {
    expect(new Set(contrastPairs.map((pair) => pair.min))).toEqual(new Set([4.5, 3]));
  });

  it('are all used by at least one contrast pair or are documented non-text roles', () => {
    const used = new Set<ColorToken>(contrastPairs.flatMap((pair) => [pair.fg, pair.bg]));
    const nonText: ColorToken[] = ['borderSubtle', 'overlay'];
    const unused = (Object.keys(colors) as ColorToken[]).filter(
      (name) => !used.has(name) && !nonText.includes(name),
    );
    expect(unused).toEqual([]);
  });
});

describe('text over photos', () => {
  it('composites correctly', () => {
    expect(compositeOver('#00000080', '#FFFFFF')).toBe('#7F7F7F');
    expect(compositeOver('#FF0000FF', '#FFFFFF')).toBe('#FF0000');
    expect(compositeOver('#FF000000', '#123456')).toBe('#123456');
  });

  it.each(scrimPairs.map((pair) => [`${pair.fg} over ${pair.bg} on ${pair.photo}`, pair] as const))(
    'meets its minimum in the worst case: %s',
    (_label, pair) => {
      const scrimOverPhoto = compositeOver(colors[pair.bg], pair.photo);
      expect(contrastRatio(colors[pair.fg], scrimOverPhoto)).toBeGreaterThanOrEqual(pair.min);
    },
  );

  it('keeps the scrim opaque enough that white text passes over pure white', () => {
    expect(hexAlpha(colors.overlay)).toBeGreaterThanOrEqual(0.7);
  });

  it('is documented in section 4.3 with the computed ratio', () => {
    const documented = tableRows('4.3 Text over photos').map(([fg, bg, ratio, min, use]) => ({
      fg,
      bg,
      ratio,
      min: Number(min),
      use,
    }));
    const computed = scrimPairs.map((pair) => ({
      fg: pair.fg,
      bg: pair.bg,
      ratio: contrastRatio(colors[pair.fg], compositeOver(colors[pair.bg], pair.photo)).toFixed(2),
      min: pair.min,
      use: pair.use,
    }));
    expect(documented).toEqual(computed);
  });
});

describe('DESIGN_SYSTEM.md section 4 agrees with the code', () => {
  it('lists exactly the code color tokens with the same hex values', () => {
    const documented = Object.fromEntries(
      tableRows('4.1 Tokens').map(([name, hex]) => [name, hex.toUpperCase()]),
    );
    const code = Object.fromEntries(
      Object.entries(colors).map(([name, hex]) => [name, hex.toUpperCase()]),
    );
    expect(documented).toEqual(code);
  });

  it('documents the same contrast pairs with the computed ratios', () => {
    const documented = tableRows('4.2 Contrast table').map(([fg, bg, ratio, min, use]) => ({
      fg,
      bg,
      ratio,
      min: Number(min),
      use,
    }));
    const computed = contrastPairs.map((pair) => ({
      fg: pair.fg,
      bg: pair.bg,
      ratio: contrastRatio(colors[pair.fg], colors[pair.bg]).toFixed(2),
      min: pair.min,
      use: pair.use,
    }));
    expect(documented).toEqual(computed);
  });
});

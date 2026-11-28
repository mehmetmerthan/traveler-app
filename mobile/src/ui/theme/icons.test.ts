import { tableRows } from './design-doc.test-helper';
import { categoryIcon, categoryIcons, placeCategoryCodes, uiIcons } from './icons';

// The glyph map of the installed icon font; every mapped name must exist in it.
const glyphMap: Record<
  string,
  number
> = require('@expo/vector-icons/build/vendor/react-native-vector-icons/glyphmaps/MaterialCommunityIcons.json');

describe('icons', () => {
  it('maps every one of the 16 place categories to a distinct, existing glyph', () => {
    expect(placeCategoryCodes).toHaveLength(16);
    const names = placeCategoryCodes.map((code) => categoryIcons[code]);
    expect(new Set(names).size).toBe(16);
    for (const name of names) expect(glyphMap[name]).toBeDefined();
  });

  it('only uses existing glyphs for UI icons', () => {
    for (const name of Object.values(uiIcons)) expect(glyphMap[name]).toBeDefined();
  });

  it('falls back to the OTHER icon for unknown codes', () => {
    expect(categoryIcon('SPACE_STATION')).toBe(categoryIcons.OTHER);
    expect(categoryIcon('MUSEUM')).toBe(categoryIcons.MUSEUM);
    expect(categoryIcon('toString')).toBe(categoryIcons.OTHER);
  });

  it('matches the DESIGN_SYSTEM.md category table', () => {
    const documented = Object.fromEntries(tableRows('8.2 Place category icons'));
    expect(documented).toEqual(categoryIcons);
  });
});

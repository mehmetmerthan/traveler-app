import { tableRows } from './design-doc.test-helper';
import { categoryIcons, uiIcons } from './icons';
import { aspectRatios, borderWidths } from './layout';
import { celebration, easings, listEntrance, press, springs } from './motion';
import { fontFamilies, fontLoadTimeoutMs, maxFontSizeMultiplier, textVariants } from './typography';

function numberTable(heading: string): Record<string, number> {
  return Object.fromEntries(tableRows(heading).map(([name, value]) => [name, Number(value)]));
}

/** "BricolageGrotesque_700Bold" -> { family: "Bricolage Grotesque", weight: 700, style: "Bold" } */
function describeFont(loadedName: string) {
  const match = /^([A-Za-z]+)_(\d{3})([A-Za-z]+)$/.exec(loadedName);
  if (!match) throw new Error(`Unexpected font name: ${loadedName}`);
  return {
    family: match[1].replace(/([a-z])([A-Z])/g, '$1 $2'),
    weight: Number(match[2]),
    style: match[3],
  };
}

describe('DESIGN_SYSTEM.md typography agrees with the code', () => {
  it('section 5.1 lists every font family token with family, weight and loaded name', () => {
    const rows = tableRows('5.1 Families and loading');
    expect(rows.map((row) => row[0])).toEqual(Object.keys(fontFamilies));
    for (const [token, family, weight, loaded] of rows) {
      const name = fontFamilies[token as keyof typeof fontFamilies];
      expect(loaded).toBe(name);
      const font = describeFont(name);
      expect({ family, weight: Number(weight) }).toEqual({
        family: font.family,
        weight: font.weight,
      });
    }
  });

  it('section 5.2 family and weight column matches each variant', () => {
    const documented = Object.fromEntries(
      tableRows('5.2 Type scale').map((row) => [row[0], row[1]]),
    );
    const code = Object.fromEntries(
      Object.entries(textVariants).map(([name, spec]) => {
        const font = describeFont(fontFamilies[spec.family]);
        return [name, `${font.family} ${font.style}`];
      }),
    );
    expect(documented).toEqual(code);
  });

  it('section 5.4 scaling and loading limits', () => {
    expect(numberTable('5.4 Scaling and loading limits')).toEqual({
      maxFontSizeMultiplier,
      fontLoadTimeoutMs,
    });
  });
});

describe('DESIGN_SYSTEM.md shape and motion agree with the code', () => {
  it('section 6.3 border widths', () => {
    expect(numberTable('6.3 Borders')).toEqual(borderWidths);
  });

  it('section 7.2a easings', () => {
    const documented = Object.fromEntries(
      tableRows('7.2a Easings').map(([name, points]) => [name, points.split(',').map(Number)]),
    );
    expect(documented).toEqual(easings);
  });

  it('section 7.2b springs', () => {
    const documented = Object.fromEntries(
      tableRows('7.2b Springs').map(([name, damping, stiffness, mass]) => [
        name,
        { damping: Number(damping), stiffness: Number(stiffness), mass: Number(mass) },
      ]),
    );
    expect(documented).toEqual(springs);
  });

  it('section 7.3a press feedback values', () => {
    expect(numberTable('7.3a Press feedback values')).toEqual(press);
  });

  it('section 7.3b list entrance values', () => {
    expect(numberTable('7.3b List entrance values')).toEqual(listEntrance);
  });

  it('has no disabled-opacity token, so disabled controls use color tokens only', () => {
    expect(press).not.toHaveProperty('disabledOpacity');
  });

  it('section 7.4 celebration steps', () => {
    const documented = tableRows('7.4 Celebration choreography').map(([name, delay, duration]) => ({
      name,
      delay: Number(delay),
      duration: Number(duration),
    }));
    expect(documented).toEqual(celebration.steps);
  });

  it('section 7.4a celebration parameters', () => {
    const documented = Object.fromEntries(
      tableRows('7.4a Celebration parameters').map(([name, value]) => [
        name,
        Number.isNaN(Number(value)) ? value : Number(value),
      ]),
    );
    expect(documented).toEqual({
      confettiCount: celebration.confettiCount,
      confettiGravity: celebration.confettiGravity,
      haptic: celebration.haptic,
    });
  });
});

describe('DESIGN_SYSTEM.md imagery and icons agree with the code', () => {
  it('section 8.5 aspect ratios', () => {
    const documented = Object.fromEntries(
      tableRows('8.5 Aspect ratios').map(([name, ratio]) => {
        const [w, h] = ratio.split(':').map(Number);
        return [name, w / h];
      }),
    );
    expect(documented).toEqual(aspectRatios);
  });

  it('section 8.2a navigation and action icons', () => {
    expect(Object.fromEntries(tableRows('8.2a Navigation and action icons'))).toEqual(uiIcons);
  });

  it('section 8.2 still lists every category icon', () => {
    expect(Object.fromEntries(tableRows('8.2 Place category icons'))).toEqual(categoryIcons);
  });
});

import { arch, circle, dome, poly, rect, sparkle, star, wave } from './geometry';

/**
 * Glyph drawings for the 50 collection badges and the neutral fallbacks (DESIGN_SYSTEM
 * section 11). Each glyph is a list of parts in a 48 by 48 box, back to front. A part has a
 * `role`: the three fills (`ink`, `accent`, `light`) are drawn as flat tile colors with an
 * ink outline; the three lines (`lineInk`, `lineAccent`, `lineLight`) are strokes only. Locked
 * and in-progress badges draw every part as a single-color outline, so the shapes stay
 * readable without color.
 */
export type GlyphRole = 'ink' | 'accent' | 'light' | 'lineInk' | 'lineAccent' | 'lineLight';

export type GlyphPart = { readonly d: string; readonly role: GlyphRole };

const ink = (d: string): GlyphPart => ({ d, role: 'ink' });
const accent = (d: string): GlyphPart => ({ d, role: 'accent' });
const light = (d: string): GlyphPart => ({ d, role: 'light' });
const lineInk = (d: string): GlyphPart => ({ d, role: 'lineInk' });
const lineAccent = (d: string): GlyphPart => ({ d, role: 'lineAccent' });
const lineLight = (d: string): GlyphPart => ({ d, role: 'lineLight' });

const scallops = (count: number, depth: number) => `q-3 ${depth} -6 0`.repeat(count);

/** Landmark silhouettes (SEED_CATALOG 3.1). */
const landmarks = {
  'lm-topkapi': [
    ink(rect(6, 32, 36, 8)),
    light(rect(8, 20, 8, 12)),
    accent(
      poly([
        [7, 20],
        [12, 10],
        [17, 20],
      ]),
    ),
    light(rect(32, 20, 8, 12)),
    accent(
      poly([
        [31, 20],
        [36, 10],
        [41, 20],
      ]),
    ),
    light(rect(18, 26, 12, 6)),
    ink(dome(24, 26, 6)),
    accent(arch(21, 40, 6, 7)),
  ],
  'lm-ayasofya': [
    light(rect(6, 32, 36, 8)),
    light(dome(11, 34, 6)),
    light(dome(37, 34, 6)),
    ink(dome(24, 32, 11)),
    lineInk('M24 21V13'),
    ink(rect(1, 18, 4, 22)),
    accent(
      poly([
        [1, 18],
        [3, 12],
        [5, 18],
      ]),
    ),
    ink(rect(43, 18, 4, 22)),
    accent(
      poly([
        [43, 18],
        [45, 12],
        [47, 18],
      ]),
    ),
  ],
  'lm-galata': [
    light(rect(17, 20, 14, 22)),
    ink(rect(14, 18, 20, 4)),
    accent(
      poly([
        [16, 18],
        [24, 5],
        [32, 18],
      ]),
    ),
    ink(rect(22, 26, 4, 7)),
    ink(rect(14, 40, 20, 3)),
  ],
  'lm-sultanahmet': [
    light(rect(6, 30, 36, 10)),
    light(dome(12, 32, 6)),
    light(dome(36, 32, 6)),
    ink(dome(24, 30, 9)),
    lineInk('M24 21V15'),
    accent('M24 8a3 3 0 1 0 2.5 4.5a2.4 2.4 0 1 1-2.5-4.5z'),
    ink(rect(2, 14, 3, 26)),
    accent(
      poly([
        [2, 14],
        [3.5, 8],
        [5, 14],
      ]),
    ),
    ink(rect(43, 14, 3, 26)),
    accent(
      poly([
        [43, 14],
        [44.5, 8],
        [46, 14],
      ]),
    ),
  ],
  'lm-kiz-kulesi': [
    light(rect(20, 18, 8, 14)),
    accent(
      poly([
        [19, 18],
        [24, 9],
        [29, 18],
      ]),
    ),
    ink(rect(23, 5, 2, 5)),
    ink(
      poly([
        [10, 32],
        [38, 32],
        [34, 38],
        [14, 38],
      ]),
    ),
    lineAccent(wave(4, 42, 6, 7)),
  ],
  'lm-dolmabahce': [
    ink(rect(6, 36, 36, 4)),
    light(rect(8, 26, 32, 10)),
    light(rect(18, 20, 12, 6)),
    accent(
      poly([
        [16, 20],
        [24, 12],
        [32, 20],
      ]),
    ),
    lineInk('M12 28v8M17 28v8M31 28v8M36 28v8'),
    ink(arch(22, 36, 4, 6)),
  ],
  'lm-anitkabir': [
    ink(rect(6, 38, 36, 3)),
    ink(rect(9, 35, 30, 3)),
    ink(rect(8, 16, 32, 5)),
    accent(rect(10, 21, 28, 2)),
    lineInk('M12 23v12M18 23v12M24 23v12M30 23v12M36 23v12'),
    ink(rect(21, 11, 6, 5)),
  ],
  'lm-efes': [
    light(rect(6, 22, 36, 18)),
    ink(arch(9, 40, 7, 11)),
    ink(arch(20.5, 40, 7, 11)),
    ink(arch(32, 40, 7, 11)),
    ink(rect(5, 22, 38, 3)),
    lineInk('M10 22V14M18 22V14M30 22V14M38 22V14'),
    accent(
      poly([
        [8, 14],
        [24, 6],
        [40, 14],
      ]),
    ),
  ],
  'lm-gobeklitepe': [
    ink(rect(8, 14, 18, 6)),
    ink(rect(13, 20, 8, 22)),
    lineAccent('M14 27l3 3 3-3'),
    accent(circle(17, 36, 1.8)),
    ink(rect(30, 24, 12, 5)),
    ink(rect(33, 29, 6, 13)),
    lineInk('M4 42h40'),
  ],
  'lm-kapadokya': [
    light(
      poly([
        [6, 42],
        [13, 16],
        [20, 42],
      ]),
    ),
    ink(
      poly([
        [10.8, 24],
        [13, 16],
        [15.2, 24],
      ]),
    ),
    light(
      poly([
        [17, 42],
        [25, 12],
        [33, 42],
      ]),
    ),
    ink(
      poly([
        [22, 22],
        [25, 12],
        [28, 22],
      ]),
    ),
    light(
      poly([
        [30, 42],
        [36, 24],
        [42, 42],
      ]),
    ),
    ink(
      poly([
        [34, 29],
        [36, 24],
        [38, 29],
      ]),
    ),
    accent(circle(38, 10, 5)),
    ink(rect(37, 17, 2, 2)),
    lineInk('M34.5 14l2.5 3M41.5 14l-2.5 3'),
  ],
  'lm-pamukkale': [
    light(`M6 14h36v4${scallops(6, 4)}z`),
    ink(`M6 22h36v4${scallops(6, 4)}z`),
    light(`M6 30h36v4${scallops(6, 4)}z`),
    accent(`M6 38h36v3${scallops(6, 3)}z`),
  ],
  'lm-sumela': [
    ink(
      poly([
        [4, 42],
        [14, 8],
        [28, 8],
        [44, 42],
      ]),
    ),
    light(rect(18, 22, 14, 10)),
    accent(
      poly([
        [16, 22],
        [25, 15],
        [34, 22],
      ]),
    ),
    ink(arch(21, 32, 3, 5)),
    ink(arch(27, 32, 3, 5)),
  ],
  'lm-nemrut': [
    light(
      poly([
        [3, 42],
        [24, 14],
        [45, 42],
      ]),
    ),
    ink('M8 42V28a4 4 0 0 1 8 0V42z'),
    ink('M19.5 42V24a4.5 4.5 0 0 1 9 0V42z'),
    accent(
      poly([
        [19.5, 24],
        [24, 12],
        [28.5, 24],
      ]),
    ),
    ink('M32 42V28a4 4 0 0 1 8 0V42z'),
  ],
  'lm-troya': [
    ink(rect(9, 24, 20, 9)),
    ink(
      poly([
        [26, 24],
        [32, 10],
        [37, 12],
        [34, 26],
      ]),
    ),
    ink(
      poly([
        [32, 10],
        [36, 6],
        [43, 10],
        [41, 14],
        [37, 12],
      ]),
    ),
    ink(rect(11, 33, 3, 9)),
    ink(rect(16, 33, 3, 9)),
    ink(rect(23, 33, 3, 9)),
    ink(rect(28, 33, 3, 9)),
    accent(rect(12, 27, 14, 2)),
    lineInk('M9 25l-4 8'),
    light(circle(39, 9.5, 1.1)),
  ],
  'lm-aspendos': [
    light(rect(10, 32, 28, 8)),
    ink(arch(13, 40, 5, 6)),
    ink(arch(21.5, 40, 5, 6)),
    ink(arch(30, 40, 5, 6)),
    lineInk('M4 32a20 20 0 0 1 40 0M9 32a15 15 0 0 1 30 0M14 32a10 10 0 0 1 20 0'),
    lineAccent('M24 32V22'),
  ],
  'lm-bergama': [
    ink('M2 42Q24 22 46 42z'),
    ink(rect(13, 31, 22, 2)),
    lineLight('M17 24v7M21 24v7M27 24v7M31 24v7'),
    ink(rect(14, 22, 20, 2)),
    accent(
      poly([
        [14, 22],
        [24, 14],
        [34, 22],
      ]),
    ),
  ],
  'lm-ani': [
    light(
      poly([
        [6, 42],
        [6, 16],
        [12, 20],
        [16, 12],
        [21, 19],
        [26, 14],
        [31, 22],
        [36, 17],
        [42, 22],
        [42, 42],
      ]),
    ),
    accent(arch(19, 42, 10, 16)),
    ink(arch(9, 34, 4, 7)),
    ink(arch(35, 36, 4, 7)),
  ],
  'lm-ishak-pasa': [
    light(
      poly([
        [2, 42],
        [20, 16],
        [46, 42],
      ]),
    ),
    light(rect(10, 28, 28, 14)),
    ink(dome(20, 28, 5)),
    ink(rect(33, 14, 3, 14)),
    accent(
      poly([
        [33, 14],
        [34.5, 9],
        [36, 14],
      ]),
    ),
    accent(arch(22, 42, 8, 12)),
    ink(rect(13, 33, 3, 4)),
    ink(rect(34, 33, 3, 4)),
  ],
  'lm-mevlana': [
    light(rect(10, 32, 28, 10)),
    light(rect(16, 26, 16, 6)),
    accent(
      poly([
        [16, 26],
        [24, 8],
        [32, 26],
      ]),
    ),
    lineInk('M24 10V26M20 16l-2 10M28 16l2 10'),
    lineInk('M24 8V3'),
    ink(arch(21, 42, 6, 8)),
  ],
  'lm-selimiye': [
    light(rect(10, 28, 28, 12)),
    ink(dome(24, 30, 10)),
    lineInk('M24 20V14'),
    ink(arch(21, 40, 6, 7)),
    ink(rect(3, 12, 3, 28)),
    accent(
      poly([
        [3, 12],
        [4.5, 4],
        [6, 12],
      ]),
    ),
    lineInk('M1 22h7'),
    ink(rect(42, 12, 3, 28)),
    accent(
      poly([
        [42, 12],
        [43.5, 4],
        [45, 12],
      ]),
    ),
    lineInk('M40 22h7'),
  ],
  'lm-safranbolu': [
    light(rect(5, 26, 16, 16)),
    ink(
      poly([
        [3, 26],
        [13, 14],
        [23, 26],
      ]),
    ),
    light(rect(26, 22, 16, 20)),
    ink(
      poly([
        [24, 22],
        [34, 10],
        [44, 22],
      ]),
    ),
    lineAccent('M5 34h16M13 26v16M26 32h16M34 22v20'),
  ],
  'lm-zeugma': [
    ...Array.from({ length: 16 }, (_, index): GlyphPart => {
      const column = index % 4;
      const row = Math.floor(index / 4);
      const d = rect(8 + column * 8, 8 + row * 8, 8, 8);
      if ((column + row) % 2 === 1) return light(d);
      return row % 2 === 0 ? ink(d) : accent(d);
    }),
    light(circle(24, 24, 8)),
    lineInk('M20 22.5h3M25 22.5h3M21 27q3 2 6 0'),
  ],
  'lm-oludeniz': [
    accent('M8 18Q24 2 40 18Q32 14 24 14T8 18z'),
    lineInk('M8 18L24 28M40 18L24 28'),
    ink(rect(22, 28, 4, 5)),
    lineAccent(wave(4, 38, 6, 7)),
    lineInk(wave(8, 43, 6, 6)),
  ],
  'lm-uzungol': [
    ink(
      poly([
        [2, 30],
        [14, 12],
        [22, 24],
        [28, 16],
        [46, 30],
      ]),
    ),
    light(rect(2, 30, 44, 12)),
    lineInk('M8 35h10M24 35h14M12 39h12M30 39h8'),
    accent(
      poly([
        [8, 30],
        [11, 21],
        [14, 30],
      ]),
    ),
    accent(
      poly([
        [16, 30],
        [19, 23],
        [22, 30],
      ]),
    ),
  ],
  'lm-bodrum-kalesi': [
    light('M8 40V19h4v3h4v-3h4v3h4v-3h4v3h4v-3h4v3h4v-3h4v3h4V40z'),
    ink(rect(19, 12, 10, 10)),
    lineInk('M24 12V5'),
    accent(
      poly([
        [24, 5],
        [32, 7.5],
        [24, 10],
      ]),
    ),
    accent(arch(21, 40, 6, 9)),
  ],
} satisfies Record<string, readonly GlyphPart[]>;

/** City emblems (SEED_CATALOG 3.2). */
const cities = {
  'city-istanbul': [
    ink(rect(12, 10, 3, 24)),
    ink(rect(33, 10, 3, 24)),
    ink(rect(3, 30, 42, 3)),
    lineInk('M3 30Q10 30 13.5 12Q24 34 34.5 12Q38 30 45 30'),
    lineAccent(wave(4, 40, 6, 7)),
  ],
  'city-ankara': [
    ink(rect(21, 18, 6, 24)),
    accent(
      poly([
        [8, 14],
        [40, 14],
        [34, 22],
        [14, 22],
      ]),
    ),
    light(rect(12, 10, 24, 4)),
    lineInk('M24 10V3'),
    ink(rect(17, 40, 14, 3)),
  ],
  'city-izmir': [
    ink(rect(17, 16, 14, 18)),
    ink(rect(14, 34, 20, 8)),
    light(circle(24, 24, 5)),
    lineInk('M24 24V21M24 24l2 1.5'),
    accent(dome(24, 16, 7)),
    lineInk('M24 9V4'),
  ],
  'city-antalya': [
    light(rect(18, 18, 12, 24)),
    lineInk('M21 18v24M24 18v24M27 18v24'),
    ink(rect(16, 16, 16, 3)),
    accent(
      poly([
        [18, 16],
        [24, 4],
        [30, 16],
      ]),
    ),
    ink(rect(14, 40, 20, 3)),
  ],
  'city-bursa': [
    light(rect(6, 26, 36, 14)),
    ink(dome(10.5, 26, 4.5)),
    ink(dome(19.5, 26, 4.5)),
    ink(dome(28.5, 26, 4.5)),
    ink(dome(37.5, 26, 4.5)),
    ink(rect(2, 12, 3, 28)),
    accent(
      poly([
        [2, 12],
        [3.5, 6],
        [5, 12],
      ]),
    ),
    ink(rect(43, 12, 3, 28)),
    accent(
      poly([
        [43, 12],
        [44.5, 6],
        [46, 12],
      ]),
    ),
    accent(arch(21, 40, 6, 8)),
  ],
  'city-konya': [
    accent(rect(21, 4, 6, 8)),
    light(circle(24, 15, 3)),
    ink(
      poly([
        [20, 18],
        [28, 18],
        [27, 26],
        [21, 26],
      ]),
    ),
    lineInk('M27 19L38 11M21 19L10 27'),
    light('M12 42Q14 28 24 26Q34 28 36 42z'),
    lineAccent('M12 42h24'),
  ],
  'city-trabzon': [
    ink('M8 34h32l-5 8H13z'),
    lineInk('M24 34V6'),
    light(
      poly([
        [24, 8],
        [38, 30],
        [24, 30],
      ]),
    ),
    accent(
      poly([
        [22, 12],
        [10, 30],
        [22, 30],
      ]),
    ),
  ],
  'city-gaziantep': [
    light('M24 6C13 6 8 16 8 26s7 16 16 16 16-6 16-16S35 6 24 6z'),
    accent('M24 12c-6 0-9 6-9 12s4 12 9 12 9-6 9-12-3-12-9-12z'),
    lineLight('M20 22q1-4 4-5'),
    lineInk('M24 6v6'),
  ],
  'city-edirne': [
    ink(rect(3, 20, 42, 4)),
    light(rect(5, 24, 38, 14)),
    ink(arch(9, 38, 8, 12)),
    ink(arch(20, 38, 8, 14)),
    ink(arch(31, 38, 8, 12)),
    accent(dome(24, 20, 5)),
    lineAccent('M2 42h44'),
  ],
  'city-mardin': [
    light(rect(4, 32, 12, 10)),
    light(rect(14, 24, 12, 18)),
    light(rect(24, 16, 12, 26)),
    light(rect(34, 24, 10, 18)),
    accent(dome(30, 16, 6)),
    ink(arch(7, 40, 4, 5)),
    ink(arch(17, 38, 4, 5)),
    ink(arch(27, 28, 4, 5)),
    ink(arch(27, 38, 4, 5)),
    ink(arch(37, 38, 4, 5)),
  ],
  'city-canakkale': [
    lineInk('M27 9a3 3 0 1 0-6 0a3 3 0 1 0 6 0z'),
    lineInk('M24 12V38M16 18h16'),
    lineInk('M10 28Q12 40 24 40Q36 40 38 28'),
    ink(
      poly([
        [6, 27],
        [14, 27],
        [10, 34],
      ]),
    ),
    ink(
      poly([
        [34, 27],
        [42, 27],
        [38, 34],
      ]),
    ),
    lineAccent('M4 44q3-3 6 0t6 0t6 0t6 0t6 0t6 0t6 0'),
  ],
  'city-mugla': [
    ink(
      poly([
        [14, 18],
        [4, 15],
        [5, 22],
        [14, 24],
      ]),
    ),
    ink(
      poly([
        [34, 18],
        [44, 15],
        [43, 22],
        [34, 24],
      ]),
    ),
    ink(
      poly([
        [16, 34],
        [9, 40],
        [14, 40],
        [19, 36],
      ]),
    ),
    ink(
      poly([
        [32, 34],
        [39, 40],
        [34, 40],
        [29, 36],
      ]),
    ),
    ink(
      poly([
        [22, 38],
        [24, 44],
        [26, 38],
      ]),
    ),
    light('M24 12c-8 0-12 8-12 15s5 11 12 11 12-4 12-11-4-15-12-15z'),
    accent(
      poly([
        [24, 17],
        [30, 21],
        [30, 28],
        [24, 32],
        [18, 28],
        [18, 21],
      ]),
    ),
    lineInk('M24 12V17M14 22l4 1M34 22l-4 1M24 32v6'),
    accent(circle(24, 8, 4)),
  ],
} satisfies Record<string, readonly GlyphPart[]>;

/** Achievement symbols (SEED_CATALOG 3.3). */
const achievements = {
  'ach-first-step': [
    ink('M20 20c-4 0-6 5-6 10s2 10 7 10 7-4 7-9c0-7-3-11-8-11z'),
    accent(circle(15.5, 15, 2.4)),
    accent(circle(21.5, 12, 2.4)),
    accent(circle(27.5, 13, 2.2)),
    accent(circle(31.5, 17.5, 2)),
    accent(circle(37, 38, 1.6)),
    accent(circle(41, 33, 1.6)),
  ],
  'ach-new-traveler': [
    lineInk('M18 16V10h12v6'),
    ink(rect(8, 16, 32, 24)),
    light(rect(15, 16, 3, 24)),
    light(rect(30, 16, 3, 24)),
    accent(rect(21, 24, 6, 6)),
  ],
  'ach-experienced-traveler': [
    lineInk('M41 24a17 17 0 1 0-34 0a17 17 0 1 0 34 0z'),
    accent(
      poly([
        [24, 9],
        [28, 24],
        [20, 24],
      ]),
    ),
    light(
      poly([
        [24, 39],
        [28, 24],
        [20, 24],
      ]),
    ),
    ink(circle(24, 24, 2)),
    lineInk('M24 3V6M24 42v3M3 24h3M42 24h3'),
  ],
  'ach-master-traveler': [
    ink(
      poly([
        [8, 36],
        [6, 16],
        [15, 25],
        [24, 12],
        [33, 25],
        [42, 16],
        [40, 36],
      ]),
    ),
    light(rect(8, 36, 32, 4)),
    accent(circle(6, 14, 2.2)),
    accent(circle(24, 9, 2.2)),
    accent(circle(42, 14, 2.2)),
    accent(circle(24, 31, 2.4)),
  ],
  'ach-city-explorer': [
    ink(rect(6, 24, 9, 18)),
    ink(rect(16, 16, 10, 26)),
    ink(rect(27, 22, 8, 20)),
    ink(rect(36, 28, 7, 14)),
    light(rect(9, 27, 3, 3)),
    light(rect(19, 20, 4, 3)),
    light(rect(19, 27, 4, 3)),
    light(rect(19, 34, 4, 3)),
    accent('M36 4a7 7 0 0 0-7 7c0 5 7 12 7 12s7-7 7-12a7 7 0 0 0-7-7z'),
    light(circle(36, 11, 2.4)),
  ],
  'ach-anatolia-explorer': [
    ink(
      poly([
        [2, 40],
        [18, 12],
        [26, 24],
        [32, 16],
        [46, 40],
      ]),
    ),
    light(
      poly([
        [14, 20],
        [18, 12],
        [22, 20],
        [18, 18],
      ]),
    ),
    lineInk('M18 12V4'),
    accent(
      poly([
        [18, 4],
        [27, 6.5],
        [18, 9],
      ]),
    ),
    lineInk('M2 40h44'),
  ],
  'ach-turkey-explorer': [
    light(
      poly([
        [3, 24],
        [8, 18],
        [15, 19],
        [20, 15],
        [27, 17],
        [33, 14],
        [40, 17],
        [45, 22],
        [40, 27],
        [33, 26],
        [27, 30],
        [20, 28],
        [14, 31],
        [8, 29],
      ]),
    ),
    accent(star(24, 22, 7, 3, 5)),
    lineInk('M12 38h24'),
  ],
  'ach-world-traveler': [
    light(circle(24, 24, 15)),
    lineInk('M24 9a7 15 0 0 0 0 30a7 15 0 0 0 0-30z'),
    lineInk('M9 24h30M12 16h24M12 32h24'),
    lineAccent('M6 32C16 42 38 30 44 14'),
    accent(circle(44, 14, 2.4)),
  ],
  'ach-night-traveler': [
    ink('M32 8A17 17 0 1 0 40 32A13 13 0 0 1 32 8z'),
    accent(sparkle(36, 14, 6)),
    accent(sparkle(41, 28, 3.5)),
    accent(sparkle(30, 38, 3)),
  ],
  'ach-photographer': [
    ink(rect(6, 16, 36, 24)),
    ink(
      poly([
        [16, 16],
        [19, 10],
        [29, 10],
        [32, 16],
      ]),
    ),
    light(circle(24, 28, 8)),
    accent(circle(24, 28, 4.5)),
    light(rect(34, 19, 5, 3)),
  ],
  'ach-museum-lover': [
    light('M19 12Q8 16 10 28Q12 38 20 40H28Q36 38 38 28Q40 16 29 12z'),
    ink(rect(17, 5, 14, 3)),
    ink(rect(19, 8, 10, 5)),
    lineInk('M19 13Q10 11 11 22M29 13Q38 11 37 22'),
    accent(rect(11, 22, 26, 3)),
    lineInk('M14 31l3 3 3-3 3 3 3-3 3 3 3-3'),
    ink(rect(19, 40, 10, 3)),
  ],
  'ach-nature-lover': [
    ink('M10 38C8 20 20 8 40 8c0 20-10 32-30 30z'),
    lineLight('M12 36Q22 24 36 12'),
    lineLight('M20 29l9-1M26 22l8-1M16 34l1-6'),
    lineInk('M10 38L6 43'),
    accent(circle(38, 38, 3)),
  ],
  'ach-history-buff': [
    light(rect(12, 10, 24, 26)),
    ink('M10 10a3 3 0 0 1 3-3h22a3 3 0 0 1 3 3a3 3 0 0 1-3 3H13a3 3 0 0 1-3-3z'),
    ink('M10 36a3 3 0 0 1 3-3h22a3 3 0 0 1 3 3a3 3 0 0 1-3 3H13a3 3 0 0 1-3-3z'),
    lineInk('M17 19h14M17 24h14M17 29h9'),
    accent(circle(32, 30, 3)),
  ],
} satisfies Record<string, readonly GlyphPart[]>;

/** Laurel wreath of the monthly winner medals (the rank numeral is drawn on top of it). */
export const laurel: readonly GlyphPart[] = [
  lineInk('M20 40Q7 32 11 11'),
  lineInk('M28 40Q41 32 37 11'),
  accent(circle(11.5, 17, 2.4)),
  accent(circle(9.5, 24, 2.4)),
  accent(circle(11.5, 31, 2.4)),
  accent(circle(36.5, 17, 2.4)),
  accent(circle(38.5, 24, 2.4)),
  accent(circle(36.5, 31, 2.4)),
];

/** Neutral drawings for a key the app does not know, one per group (DESIGN_SYSTEM 11.6). */
export const fallbackGlyphs = {
  LANDMARK: [
    ink('M24 4a12 12 0 0 0-12 12c0 9 12 26 12 26s12-17 12-26A12 12 0 0 0 24 4z'),
    light(circle(24, 16, 4.5)),
    lineInk('M10 44h28'),
  ],
  CITY: [
    ink(rect(8, 22, 12, 20)),
    ink(rect(22, 10, 16, 32)),
    light(rect(11, 26, 3, 3)),
    light(rect(11, 33, 3, 3)),
    light(rect(26, 15, 3, 3)),
    light(rect(32, 15, 3, 3)),
    light(rect(26, 22, 3, 3)),
    light(rect(32, 22, 3, 3)),
    accent(rect(26, 32, 8, 10)),
  ],
  ACHIEVEMENT: [accent(star(24, 25, 18, 8, 5)), ink(circle(24, 25, 3.5))],
  MONTHLY: [...laurel, accent(star(24, 24, 9, 4, 5))],
} satisfies Record<string, readonly GlyphPart[]>;

/** Every collection glyph by artwork key. */
export const glyphs = {
  ...landmarks,
  ...cities,
  ...achievements,
} satisfies Record<string, readonly GlyphPart[]>;

export type GlyphKey = keyof typeof glyphs;

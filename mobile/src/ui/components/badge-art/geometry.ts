/**
 * Path helpers for the badge artwork (DESIGN_SYSTEM section 11). Glyphs are drawn in a 48 by 48
 * box and frames in a 100 by 100 box; these functions only build SVG path strings, so the art
 * stays plain data and every shape is original work of the team (D-011).
 */

const round = (value: number): number => Math.round(value * 100) / 100;

/** Rectangle `M x y h w v h h -w z`. */
export const rect = (x: number, y: number, w: number, h: number): string =>
  `M${x} ${y}h${w}v${h}h${-w}z`;

/** Circle of radius `r` around (cx, cy). */
export const circle = (cx: number, cy: number, r: number): string =>
  `M${round(cx - r)} ${cy}a${r} ${r} 0 1 0 ${round(2 * r)} 0a${r} ${r} 0 1 0 ${round(-2 * r)} 0z`;

/** Closed polygon through the given points. */
export const poly = (points: readonly (readonly [number, number])[]): string =>
  `${points.map(([x, y], index) => `${index === 0 ? 'M' : 'L'}${x} ${y}`).join('')}z`;

/** Half disc standing on `baseY` (a dome). */
export const dome = (cx: number, baseY: number, r: number): string =>
  `M${round(cx - r)} ${baseY}a${r} ${r} 0 0 1 ${round(2 * r)} 0z`;

/** Door or window with a round head, standing on `baseY`, `w` wide and `h` tall. */
export const arch = (x: number, baseY: number, w: number, h: number): string =>
  `M${x} ${baseY}v${round(-(h - w / 2))}a${round(w / 2)} ${round(w / 2)} 0 0 1 ${w} 0v${round(h - w / 2)}z`;

/** A wavy line of `count` crests starting at (x, y), each `width` wide. */
export const wave = (x: number, y: number, width: number, count: number, height = 3): string =>
  `M${x} ${y}q${round(width / 2)} ${-height} ${width} 0${`t${width} 0`.repeat(count - 1)}`;

/** Star with `points` tips, outer radius `outer`, inner radius `inner`, one tip pointing up. */
export function star(cx: number, cy: number, outer: number, inner: number, points: number): string {
  const vertices: [number, number][] = [];
  for (let index = 0; index < points * 2; index += 1) {
    const radius = index % 2 === 0 ? outer : inner;
    const angle = -Math.PI / 2 + (index * Math.PI) / points;
    vertices.push([round(cx + radius * Math.cos(angle)), round(cy + radius * Math.sin(angle))]);
  }
  return poly(vertices);
}

/** Four-pointed sparkle (the mark of a special badge). */
export const sparkle = (cx: number, cy: number, r: number): string =>
  `M${cx} ${round(cy - r)}Q${cx} ${cy} ${round(cx + r)} ${cy}Q${cx} ${cy} ${cx} ${round(cy + r)}Q${cx} ${cy} ${round(cx - r)} ${cy}Q${cx} ${cy} ${cx} ${round(cy - r)}z`;

/** Regular polygon with a vertex pointing up. */
export function regularPolygon(cx: number, cy: number, r: number, sides: number): string {
  const vertices: [number, number][] = [];
  for (let index = 0; index < sides; index += 1) {
    const angle = -Math.PI / 2 + (index * 2 * Math.PI) / sides;
    vertices.push([round(cx + r * Math.cos(angle)), round(cy + r * Math.sin(angle))]);
  }
  return poly(vertices);
}

/** Stamp outline: a circle with `bumps` scallops of height `bump` around radius `r`. */
export function scallop(cx: number, cy: number, r: number, bumps: number, bump: number): string {
  const point = (angle: number, radius: number) =>
    `${round(cx + radius * Math.cos(angle))} ${round(cy + radius * Math.sin(angle))}`;
  const step = (2 * Math.PI) / bumps;
  let d = `M${point(0, r)}`;
  for (let index = 0; index < bumps; index += 1) {
    const mid = index * step + step / 2;
    d += `Q${point(mid, r + 2 * bump)} ${point((index + 1) * step, r)}`;
  }
  return `${d}z`;
}

/** Number of the numeric arguments each SVG path command takes (for the validity test). */
export const pathArgumentCounts: Readonly<Record<string, number>> = {
  M: 2,
  L: 2,
  H: 1,
  V: 1,
  C: 6,
  S: 4,
  Q: 4,
  T: 2,
  A: 7,
  Z: 0,
};

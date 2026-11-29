/**
 * The arithmetic of the photo zoom, kept apart from the gesture code so it can be tested. Every
 * function is a worklet: it runs on the UI thread inside the gesture callbacks. Positions are
 * measured from the center of the photo area, scale is 1 at fit size.
 */

/** `value` limited to the range `low` to `high`. */
export function clamp(value: number, low: number, high: number): number {
  'worklet';
  return Math.min(Math.max(value, low), high);
}

/** The furthest the photo can be moved along one axis at `scale` before an edge would show. */
export function edgeLimit(size: number, scale: number): number {
  'worklet';
  return (size * (scale - 1)) / 2;
}

/**
 * The translation that keeps the point under the fingers where it was while the scale grows by
 * `ratio` (new scale divided by the scale when the gesture began). `focal` is the point relative
 * to the center and `start` the translation when the gesture began. The result is kept inside
 * the photo's edges for `scale`.
 */
export function zoomTranslation(
  focal: number,
  start: number,
  ratio: number,
  size: number,
  scale: number,
): number {
  'worklet';
  const limit = edgeLimit(size, scale);
  return clamp(focal - ratio * (focal - start), -limit, limit);
}

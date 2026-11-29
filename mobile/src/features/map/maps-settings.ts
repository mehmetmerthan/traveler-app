/**
 * Technical map presentation values (not rules): how much ground a place preview shows, and how
 * the visit map groups and frames markers. A delta is the visible span in degrees of latitude or
 * longitude; 0.006 is about 650 m.
 */
export const placePreviewDelta = 0.006;

/** Markers closer than this on screen (points) are grouped into one cluster marker. */
export const clusterRadiusPoints = 56;
/** From this zoom level on (about 40 m per cluster cell) markers are never grouped. */
export const clusterMaxZoom = 17;
/** Width of a world map at zoom 0, in points (the Web Mercator tile size). */
export const worldTileSize = 256;
/** Extra margin around the fitted markers: 1.35 leaves a fifth of the span free on each side. */
export const fitPadding = 1.35;
/** Markers outside the view are not drawn, but ones within this many extra view widths are. */
export const viewportMargin = 0.5;
/** Tightest framing (about 220 m), so a single place or a cluster of identical places stays sane. */
export const minRegionDelta = 0.002;
/** Widest framing of the zoom controls and of a fit, in degrees of latitude. */
export const maxLatitudeDelta = 150;
/** One press of a zoom control halves or doubles the visible span. */
export const zoomStep = 2;
/** Animation of programmatic moves, in milliseconds (zero under reduce motion). */
export const regionAnimationMs = 350;
/** Share of the window height the map claims when the aspect of the frame is estimated. */
export const mapHeightShare = 0.6;
/** Time a custom marker view keeps being re-captured after it mounts, in milliseconds. */
export const markerSettleMs = 600;
/** Rows added to a long list in the regions sheet per step. */
export const listPageSize = 50;

import {
  clusterMaxZoom,
  fitPadding,
  maxLatitudeDelta,
  minRegionDelta,
  worldTileSize,
  zoomStep,
} from './maps-settings';

/** A coordinate in degrees. */
export type Coordinate = { latitude: number; longitude: number };

/** The visible part of the map, as `react-native-maps` describes it. */
export type Region = Coordinate & { latitudeDelta: number; longitudeDelta: number };

/** A latitude and longitude box. `west > east` means it crosses the antimeridian. */
export type Bounds = { south: number; north: number; west: number; east: number };

/** Web Mercator cannot show the poles. */
const maxMercatorLatitude = 85.0511;

const clamp = (value: number, min: number, max: number) => Math.min(max, Math.max(min, value));

/** A longitude brought into [-180, 180). */
export function wrapLongitude(longitude: number): number {
  return ((((longitude + 180) % 360) + 360) % 360) - 180;
}

/** The world position of a coordinate: x and y both in [0, 1] (Web Mercator). */
export function project({ latitude, longitude }: Coordinate): { x: number; y: number } {
  const lat = clamp(latitude, -maxMercatorLatitude, maxMercatorLatitude);
  const sin = Math.sin((lat * Math.PI) / 180);
  return {
    x: (wrapLongitude(longitude) + 180) / 360,
    y: 0.5 - Math.log((1 + sin) / (1 - sin)) / (4 * Math.PI),
  };
}

/** The coordinate of a world position (inverse of `project`). */
export function unproject(x: number, y: number): Coordinate {
  const latitude = (Math.atan(Math.sinh(Math.PI * (1 - 2 * y))) * 180) / Math.PI;
  return { latitude, longitude: x * 360 - 180 };
}

/**
 * The zoom level a region corresponds to for a view that is `viewWidth` points wide: at level z
 * the whole world is `256 * 2^z` points wide.
 */
export function regionZoom(region: Region, viewWidth: number): number {
  const span = clamp(region.longitudeDelta, 1e-6, 360);
  return Math.log2((360 * Math.max(viewWidth, 1)) / (worldTileSize * span));
}

/** True when the markers are shown one by one at this zoom. */
export function isUnclusteredZoom(zoom: number): boolean {
  return zoom >= clusterMaxZoom;
}

/**
 * The smallest region that holds every coordinate, with a margin. Longitudes are measured on the
 * circle, so places on both sides of the antimeridian make a small region, not a world-wide one.
 * `aspect` (view width over height) makes the region fit a view that is not square.
 */
export function fitRegion(points: readonly Coordinate[], aspect = 1): Region | null {
  if (points.length === 0) return null;
  let south = Infinity;
  let north = -Infinity;
  for (const point of points) {
    south = Math.min(south, point.latitude);
    north = Math.max(north, point.latitude);
  }
  const lons = points.map((point) => wrapLongitude(point.longitude)).sort((a, b) => a - b);
  // The widest empty gap on the circle is the part the region leaves out.
  let gapStart = lons.length - 1;
  let gap = lons[0]! + 360 - lons[lons.length - 1]!;
  for (let i = 0; i < lons.length - 1; i++) {
    const width = lons[i + 1]! - lons[i]!;
    if (width > gap) {
      gap = width;
      gapStart = i;
    }
  }
  const first = lons[(gapStart + 1) % lons.length]!;
  const span = lons.length === 1 ? 0 : 360 - gap;

  let latitudeDelta = Math.max((north - south) * fitPadding, minRegionDelta);
  let longitudeDelta = Math.max(span * fitPadding, minRegionDelta);
  const safeAspect = aspect > 0 ? aspect : 1;
  longitudeDelta = Math.max(longitudeDelta, latitudeDelta * safeAspect);
  latitudeDelta = Math.max(latitudeDelta, longitudeDelta / safeAspect);
  return {
    latitude: clamp((south + north) / 2, -maxMercatorLatitude, maxMercatorLatitude),
    longitude: wrapLongitude(first + span / 2),
    latitudeDelta: Math.min(latitudeDelta, maxLatitudeDelta),
    longitudeDelta: Math.min(longitudeDelta, 360),
  };
}

/** The box a region shows, widened by `margin` view widths on every side. */
export function regionBounds(region: Region, margin = 0): Bounds {
  const halfLat = (region.latitudeDelta / 2) * (1 + 2 * margin);
  const halfLon = (region.longitudeDelta / 2) * (1 + 2 * margin);
  const south = clamp(region.latitude - halfLat, -90, 90);
  const north = clamp(region.latitude + halfLat, -90, 90);
  if (halfLon >= 180) return { south, north, west: -180, east: 180 };
  return {
    south,
    north,
    west: wrapLongitude(region.longitude - halfLon),
    east: wrapLongitude(region.longitude + halfLon),
  };
}

/** Whether a coordinate lies inside the box (also across the antimeridian). */
export function inBounds({ latitude, longitude }: Coordinate, bounds: Bounds): boolean {
  if (latitude < bounds.south || latitude > bounds.north) return false;
  const lon = wrapLongitude(longitude);
  return bounds.west <= bounds.east
    ? lon >= bounds.west && lon <= bounds.east
    : lon >= bounds.west || lon <= bounds.east;
}

/** The region one zoom control press leads to, or the same region at the limit. */
export function zoomRegion(region: Region, direction: 'in' | 'out'): Region {
  const factor = direction === 'in' ? 1 / zoomStep : zoomStep;
  return {
    ...region,
    latitudeDelta: clamp(region.latitudeDelta * factor, minRegionDelta, maxLatitudeDelta),
    longitudeDelta: clamp(region.longitudeDelta * factor, minRegionDelta, 360),
  };
}

/** Whether the zoom control for `direction` can still change the region. */
export function canZoom(region: Region, direction: 'in' | 'out'): boolean {
  const next = zoomRegion(region, direction);
  return (
    next.latitudeDelta !== region.latitudeDelta || next.longitudeDelta !== region.longitudeDelta
  );
}

/**
 * The region a cluster opens to: its members fitted into view, and always closer than the region
 * it was tapped in (members at the same spot would otherwise never separate).
 */
export function expandRegion(members: readonly Coordinate[], current: Region, aspect = 1): Region {
  const fit = fitRegion(members, aspect);
  if (!fit) return current;
  const tighter = zoomRegion(current, 'in');
  return {
    ...fit,
    latitudeDelta: Math.min(fit.latitudeDelta, tighter.latitudeDelta),
    longitudeDelta: Math.min(fit.longitudeDelta, tighter.longitudeDelta),
  };
}

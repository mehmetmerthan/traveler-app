import {
  inBounds,
  isUnclusteredZoom,
  project,
  unproject,
  type Bounds,
  type Coordinate,
} from './geo';
import { clusterRadiusPoints, worldTileSize } from './maps-settings';

/** A marker candidate: anything with an id and a coordinate. */
export type ClusterPoint = Coordinate & { id: string };

/** One marker on a single place. */
export type PointItem = { kind: 'point'; id: string; latitude: number; longitude: number };

/** Several places drawn as one marker. `members` are the places, in input order. */
export type ClusterItem = {
  kind: 'cluster';
  /** Stable while the same places group together, so the marker is not redrawn on every pan. */
  id: string;
  latitude: number;
  longitude: number;
  count: number;
  members: readonly ClusterPoint[];
};

export type MarkerItem = PointItem | ClusterItem;

export type ClusterIndex = {
  /**
   * What to draw at a zoom level (continuous, 256-point tiles) for markers inside `bounds`
   * (everything when omitted). Cost is linear in the number of points.
   */
  clusterAt(zoom: number, bounds?: Bounds): MarkerItem[];
  readonly size: number;
};

type Projected = { point: ClusterPoint; x: number; y: number; order: number };

/**
 * Grid clustering in the world (Web Mercator) plane, computed on the device (MAP-6). The plane is
 * cut into square cells of `radius` screen points at the zoom level; the places in one cell become
 * one cluster, placed at their mean. This is one pass over the points (a few thousand cost well
 * under a millisecond each pass) and needs no dependency. Cells are fixed to the world, so panning
 * never regroups markers; only zooming does. Cells do not wrap: two places either side of the
 * antimeridian stay separate markers, which is invisible except exactly at the seam.
 */
export function createClusterIndex(
  points: readonly ClusterPoint[],
  radius: number = clusterRadiusPoints,
): ClusterIndex {
  const projected: Projected[] = points.map((point, order) => ({
    point,
    order,
    ...project(point),
  }));

  const single = ({ point }: Projected): PointItem => ({
    kind: 'point',
    id: point.id,
    latitude: point.latitude,
    longitude: point.longitude,
  });

  return {
    size: points.length,
    clusterAt(zoom, bounds) {
      const visible = bounds
        ? projected.filter((entry) => inBounds(entry.point, bounds))
        : projected;
      if (isUnclusteredZoom(zoom)) return visible.map(single);

      const cell = radius / (worldTileSize * 2 ** Math.max(zoom, 0));
      const cells = new Map<string, Projected[]>();
      for (const entry of visible) {
        const key = `${Math.floor(entry.x / cell)}:${Math.floor(entry.y / cell)}`;
        const bucket = cells.get(key);
        if (bucket) bucket.push(entry);
        else cells.set(key, [entry]);
      }

      return [...cells.values()]
        .sort((a, b) => a[0]!.order - b[0]!.order)
        .map((bucket): MarkerItem => {
          const first = bucket[0]!;
          if (bucket.length === 1) return single(first);
          let x = 0;
          let y = 0;
          for (const entry of bucket) {
            x += entry.x;
            y += entry.y;
          }
          const center = unproject(x / bucket.length, y / bucket.length);
          return {
            kind: 'cluster',
            id: `cluster:${first.point.id}:${bucket.length}`,
            latitude: center.latitude,
            longitude: center.longitude,
            count: bucket.length,
            members: bucket.map((entry) => entry.point),
          };
        });
    },
  };
}

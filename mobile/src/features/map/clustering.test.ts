import { createClusterIndex, type ClusterPoint } from './clustering';
import {
  canZoom,
  expandRegion,
  fitRegion,
  inBounds,
  regionBounds,
  regionZoom,
  zoomRegion,
  type Region,
} from './geo';
import { clusterMaxZoom, minRegionDelta } from './maps-settings';

const istanbul = { id: 'ist', latitude: 41.0082, longitude: 28.9784 };
const galata = { id: 'gal', latitude: 41.0256, longitude: 28.9744 };
const ankara = { id: 'ank', latitude: 39.9334, longitude: 32.8597 };
const sydney = { id: 'syd', latitude: -33.8688, longitude: 151.2093 };

describe('createClusterIndex', () => {
  it('returns nothing for no points', () => {
    expect(createClusterIndex([]).clusterAt(5)).toEqual([]);
  });

  it('keeps a single point as a point at every zoom, even the world view', () => {
    const index = createClusterIndex([istanbul]);
    for (const zoom of [0, 3, 10, clusterMaxZoom, 20]) {
      expect(index.clusterAt(zoom)).toEqual([{ kind: 'point', ...istanbul }]);
    }
  });

  it('groups close places when zoomed out and separates them when zoomed in', () => {
    const index = createClusterIndex([istanbul, galata, ankara]);

    const wide = index.clusterAt(2);
    expect(wide).toHaveLength(1);
    expect(wide[0]).toMatchObject({ kind: 'cluster', count: 3 });

    // Istanbul and Galata are about 2 km apart: one marker at city level, two at street level.
    const city = index.clusterAt(9);
    expect(city.map((item) => (item.kind === 'cluster' ? item.count : 1)).sort()).toEqual([1, 2]);
    const street = index.clusterAt(15);
    expect(street).toHaveLength(3);
    expect(street.every((item) => item.kind === 'point')).toBe(true);
  });

  it('places a cluster between its members and lists them in input order', () => {
    const [cluster] = createClusterIndex([istanbul, galata]).clusterAt(8);
    if (cluster?.kind !== 'cluster') throw new Error('expected a cluster');
    expect(cluster.latitude).toBeGreaterThan(istanbul.latitude);
    expect(cluster.latitude).toBeLessThan(galata.latitude);
    expect(cluster.members.map((member) => member.id)).toEqual(['ist', 'gal']);
    expect(cluster.id).toBe('cluster:ist:2');
  });

  it('never groups at or beyond the maximum cluster zoom', () => {
    const same = [istanbul, { ...istanbul, id: 'twin' }];
    expect(createClusterIndex(same).clusterAt(clusterMaxZoom - 1)).toHaveLength(1);
    expect(createClusterIndex(same).clusterAt(clusterMaxZoom)).toHaveLength(2);
  });

  it('keeps places on the other side of the world apart', () => {
    const items = createClusterIndex([istanbul, sydney]).clusterAt(1);
    expect(items).toHaveLength(2);
  });

  it('handles places either side of the antimeridian without errors', () => {
    const east = { id: 'e', latitude: -17.7, longitude: 179.9 };
    const west = { id: 'w', latitude: -17.7, longitude: -179.9 };
    const index = createClusterIndex([east, west]);
    for (const zoom of [0, 2, 6, 12, 18]) {
      const items = index.clusterAt(zoom);
      for (const item of items) {
        expect(Number.isFinite(item.latitude)).toBe(true);
        expect(Math.abs(item.longitude)).toBeLessThanOrEqual(180);
      }
      expect(items.reduce((sum, item) => sum + (item.kind === 'cluster' ? item.count : 1), 0)).toBe(
        2,
      );
    }
  });

  it('copes with the poles and out-of-range longitudes', () => {
    const items = createClusterIndex([
      { id: 'n', latitude: 90, longitude: 0 },
      { id: 's', latitude: -90, longitude: 540 },
    ]).clusterAt(3);
    expect(items).toHaveLength(2);
    items.forEach((item) => expect(Number.isFinite(item.latitude)).toBe(true));
  });

  it('draws only the places inside the bounds', () => {
    const index = createClusterIndex([istanbul, ankara, sydney]);
    const bounds = regionBounds(
      { latitude: 40.5, longitude: 31, latitudeDelta: 4, longitudeDelta: 8 },
      0,
    );
    const ids = index.clusterAt(12, bounds).map((item) => item.id);
    expect(ids).toEqual(['ist', 'ank']);
  });

  it('draws places inside bounds that cross the antimeridian', () => {
    const east = { id: 'e', latitude: -17.7, longitude: 179.9 };
    const west = { id: 'w', latitude: -17.7, longitude: -179.9 };
    const bounds = regionBounds(
      { latitude: -17.7, longitude: 180, latitudeDelta: 2, longitudeDelta: 2 },
      0,
    );
    expect(bounds.west).toBeGreaterThan(bounds.east);
    expect(
      createClusterIndex([east, west, istanbul])
        .clusterAt(14, bounds)
        .map((item) => item.id),
    ).toEqual(['e', 'w']);
  });

  it('clusters a dense area of thousands of points quickly into few markers', () => {
    const points: ClusterPoint[] = [];
    for (let i = 0; i < 4000; i++) {
      points.push({
        id: `p${i}`,
        latitude: 41 + ((i * 7919) % 1000) / 20000,
        longitude: 29 + ((i * 104729) % 1000) / 20000,
      });
    }
    const index = createClusterIndex(points);
    const started = Date.now();
    const city = index.clusterAt(9);
    const elapsed = Date.now() - started;
    expect(city.length).toBeLessThan(20);
    expect(city.reduce((sum, item) => sum + (item.kind === 'cluster' ? item.count : 1), 0)).toBe(
      4000,
    );
    // Generous: it is one linear pass; this only guards against quadratic behavior.
    expect(elapsed).toBeLessThan(500);
    expect(index.clusterAt(15).length).toBeGreaterThan(city.length);
  });
});

describe('regions', () => {
  it('fits a single place with the tightest framing', () => {
    const region = fitRegion([istanbul])!;
    expect(region.latitude).toBeCloseTo(istanbul.latitude, 6);
    expect(region.longitude).toBeCloseTo(istanbul.longitude, 6);
    expect(region.latitudeDelta).toBe(minRegionDelta);
    expect(region.longitudeDelta).toBe(minRegionDelta);
  });

  it('returns null for no places', () => {
    expect(fitRegion([])).toBeNull();
  });

  it('fits places far apart and holds them all', () => {
    const region = fitRegion([istanbul, sydney], 1)!;
    const bounds = regionBounds(region);
    expect(inBounds(istanbul, bounds)).toBe(true);
    expect(inBounds(sydney, bounds)).toBe(true);
    expect(region.latitudeDelta).toBeLessThanOrEqual(150);
  });

  it('measures the span across the antimeridian, not the long way around', () => {
    const region = fitRegion([
      { latitude: -17.7, longitude: 179.5 },
      { latitude: -17.7, longitude: -179.5 },
    ])!;
    expect(region.longitudeDelta).toBeLessThan(5);
    expect(Math.abs(Math.abs(region.longitude) - 180)).toBeLessThan(1);
  });

  it('widens the fit for a wide frame', () => {
    const tall = fitRegion([istanbul, ankara], 0.5)!;
    const wide = fitRegion([istanbul, ankara], 2)!;
    expect(wide.longitudeDelta / wide.latitudeDelta).toBeGreaterThan(
      tall.longitudeDelta / tall.latitudeDelta,
    );
  });

  it('derives a zoom level from the span and the width of the view', () => {
    const world: Region = { latitude: 0, longitude: 0, latitudeDelta: 100, longitudeDelta: 360 };
    expect(regionZoom(world, 256)).toBeCloseTo(0);
    expect(regionZoom({ ...world, longitudeDelta: 45 }, 256)).toBeCloseTo(3);
    expect(regionZoom({ ...world, longitudeDelta: 45 }, 512)).toBeCloseTo(4);
  });

  it('zooms by halving and doubling, and stops at the limits', () => {
    const region: Region = { latitude: 41, longitude: 29, latitudeDelta: 1, longitudeDelta: 1 };
    expect(zoomRegion(region, 'in').longitudeDelta).toBeCloseTo(0.5);
    expect(zoomRegion(region, 'out').longitudeDelta).toBeCloseTo(2);
    const tightest = { ...region, latitudeDelta: minRegionDelta, longitudeDelta: minRegionDelta };
    expect(canZoom(tightest, 'in')).toBe(false);
    expect(canZoom(tightest, 'out')).toBe(true);
    const widest = { ...region, latitudeDelta: 150, longitudeDelta: 360 };
    expect(canZoom(widest, 'out')).toBe(false);
    expect(canZoom(widest, 'in')).toBe(true);
  });

  it('opens a cluster to a region that is always closer than the current one', () => {
    const current: Region = { latitude: 41, longitude: 29, latitudeDelta: 4, longitudeDelta: 4 };
    const opened = expandRegion([istanbul, galata], current);
    expect(opened.longitudeDelta).toBeLessThan(current.longitudeDelta);
    // Members at one spot: the fit is the tightest framing, never wider than half the current span.
    const same = expandRegion([istanbul, { ...istanbul, id: 'twin' }], current);
    expect(same.longitudeDelta).toBeLessThanOrEqual(current.longitudeDelta / 2);
    // Members that span more than half the view: still closer.
    const spread = expandRegion([istanbul, ankara], current);
    expect(spread.longitudeDelta).toBeLessThanOrEqual(current.longitudeDelta / 2);
  });
});

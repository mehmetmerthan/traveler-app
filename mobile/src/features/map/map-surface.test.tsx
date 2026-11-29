import { fireEvent, render, screen } from '@testing-library/react-native';
import { createRef } from 'react';

import { ThemeProvider } from '@/ui';

import { MapSurface, type MapSurfaceHandle } from './map-surface';

describe('MapSurface', () => {
  it('renders a labelled, non-interactive preview with one marker per point', async () => {
    await render(
      <ThemeProvider>
        <MapSurface
          testID="map"
          latitude={41}
          longitude={29}
          points={[{ id: 'p1', latitude: 41, longitude: 29, title: 'Galata Tower' }]}
          accessibilityLabel="Map of Galata Tower"
        />
      </ThemeProvider>,
    );
    expect(screen.getByLabelText('Map of Galata Tower')).toBeTruthy();
    expect(screen.getByTestId('map').props.pointerEvents).toBe('none');
    expect(screen.getAllByTestId('native-map-marker')).toHaveLength(1);
  });

  it('leaves an interactive map to the screen reader and accepts touches', async () => {
    await render(
      <ThemeProvider>
        <MapSurface
          testID="map"
          interactive
          latitude={41}
          longitude={29}
          accessibilityLabel="Map"
        />
      </ThemeProvider>,
    );
    expect(screen.getByTestId('map').props.pointerEvents).toBe('auto');
  });

  it('draws designed place and cluster markers and reports presses', async () => {
    const onMarkerPress = jest.fn();
    await render(
      <ThemeProvider>
        <MapSurface
          interactive
          fill
          latitude={41}
          longitude={29}
          markers={[
            { kind: 'point', id: 'p1', latitude: 41, longitude: 29, category: 'CAFE' },
            { kind: 'cluster', id: 'c1', latitude: 40, longitude: 30, count: 12 },
          ]}
          onMarkerPress={onMarkerPress}
          accessibilityLabel="Map"
        />
      </ThemeProvider>,
    );
    expect(screen.getAllByTestId('native-map-marker')).toHaveLength(2);
    await fireEvent.press(screen.getByTestId('map-marker-p1'));
    expect(onMarkerPress).toHaveBeenCalledWith(expect.objectContaining({ id: 'p1' }));
    await fireEvent.press(screen.getByTestId('map-cluster-c1'));
    expect(onMarkerPress).toHaveBeenLastCalledWith(expect.objectContaining({ kind: 'cluster' }));
  });

  it('starts at the given region, reports moves and animates on request', async () => {
    const onRegionChange = jest.fn();
    const ref = createRef<MapSurfaceHandle>();
    const region = { latitude: 41, longitude: 29, latitudeDelta: 2, longitudeDelta: 3 };
    await render(
      <ThemeProvider>
        <MapSurface
          ref={ref}
          interactive
          latitude={0}
          longitude={0}
          initialRegion={region}
          onRegionChange={onRegionChange}
          accessibilityLabel="Map"
        />
      </ThemeProvider>,
    );
    const api = (jest.requireMock('react-native-maps') as { __mapApi: any }).__mapApi;
    expect(api.props.initialRegion).toEqual(region);
    api.props.onRegionChangeComplete(region);
    expect(onRegionChange).toHaveBeenCalledWith(region);
    ref.current?.animateToRegion(region, 350);
    expect(api.animateToRegion).toHaveBeenCalledWith(region, 350);
    expect(api.props.showsUserLocation).toBe(false);
  });
});

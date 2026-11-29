import { render, screen } from '@testing-library/react-native';

import { ThemeProvider } from '@/ui';

import { MapSurface } from './map-surface';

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
});

import { render, screen } from '@testing-library/react-native';

import { initI18n } from '@/lib/i18n';
import { ThemeProvider, colors, sizes } from '@/ui';

import { ClusterMarker, MapMarker, clusterTier } from './map-marker';

initI18n('en');

type Styled = { props: { style?: unknown } };
const flat = (node: Styled) =>
  Object.assign({}, ...[node.props.style].flat(Infinity).filter(Boolean));

describe('map markers', () => {
  it('draws a category pin that is a full touch target, accent when selected', async () => {
    const { rerender } = await render(
      <ThemeProvider>
        <MapMarker testID="pin" category="MUSEUM" />
      </ThemeProvider>,
    );
    expect(flat(screen.getByTestId('pin')).width).toBe(sizes.touchTarget);
    expect(flat(screen.getByTestId('pin').children[0] as unknown as Styled).backgroundColor).toBe(
      colors.primary,
    );

    await rerender(
      <ThemeProvider>
        <MapMarker testID="pin" category="MUSEUM" selected />
      </ThemeProvider>,
    );
    expect(flat(screen.getByTestId('pin').children[0] as unknown as Styled).backgroundColor).toBe(
      colors.accent,
    );
  });

  it('draws a cluster with its count, bigger for bigger groups', async () => {
    expect(clusterTier(2)).toBe('small');
    expect(clusterTier(10)).toBe('medium');
    expect(clusterTier(100)).toBe('large');
    await render(
      <ThemeProvider>
        <ClusterMarker testID="small" count={3} />
        <ClusterMarker testID="large" count={1200} />
      </ThemeProvider>,
    );
    expect(screen.getByText('3')).toBeTruthy();
    expect(screen.getByText('1,200')).toBeTruthy();
    expect(flat(screen.getByTestId('small')).width).toBeGreaterThanOrEqual(sizes.touchTarget);
    expect(flat(screen.getByTestId('large')).width).toBeGreaterThan(
      flat(screen.getByTestId('small')).width,
    );
  });
});

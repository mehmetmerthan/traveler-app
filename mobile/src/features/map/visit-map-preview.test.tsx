import { fireEvent, screen } from '@testing-library/react-native';
import { router } from 'expo-router';

import { graphqlError } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';
import { Text } from '@/ui';

import { visitedCity, visitedCountry, visitedPlace, visitMapMock } from './test-utils';
import { VisitMapPreview } from './visit-map-preview';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  useFocusEffect: jest.fn(),
}));

beforeEach(() => jest.clearAllMocks());

const empty = <Text testID="empty-node">Nothing yet</Text>;
const render = (mocks: object[]) =>
  renderWithApi(<VisitMapPreview userId="user-1" empty={empty} />, { mocks: mocks as never });

describe('profile map preview', () => {
  it('shows a static map of the visited places with their counts and opens the map', async () => {
    const { release } = await render([
      visitMapMock('user-1', {
        places: [visitedPlace('a'), visitedPlace('b', { latitude: 39.9, longitude: 32.8 })],
        cities: [visitedCity('34', 'Istanbul'), visitedCity('06', 'Ankara')],
        countries: [visitedCountry('TR', 'Türkiye')],
      }),
    ]);
    expect(
      screen.getByTestId('map-preview-skeleton', { includeHiddenElements: true }),
    ).toBeTruthy();

    await release();

    const surface = await screen.findByTestId('map-preview-surface');
    expect(surface.props.pointerEvents).toBe('none');
    expect(screen.getAllByTestId('native-map-marker')).toHaveLength(2);
    expect(screen.getByTestId('map-preview-counts')).toHaveTextContent(
      '2 places, 2 cities, 1 country',
    );
    await fireEvent.press(
      screen.getByLabelText('Open the visit map. 2 places, 2 cities, 1 country'),
    );
    expect(router.push).toHaveBeenCalledWith(routes.visitMap('user-1'));
  });

  it('shows the empty state of the section when there are no visits', async () => {
    const { release } = await render([visitMapMock('user-1')]);
    await release();
    expect(await screen.findByTestId('empty-node')).toBeTruthy();
    expect(screen.queryByTestId('map-preview')).toBeNull();
  });

  it('says the map is private when it is hidden', async () => {
    const { release } = await render([visitMapMock('user-1', { hidden: true })]);
    await release();
    expect(await screen.findByTestId('map-preview-hidden')).toBeTruthy();
  });

  it('shows an error with a retry', async () => {
    const { release } = await render([
      { request: visitMapMock('user-1').request, result: graphqlError('INTERNAL_ERROR') },
      visitMapMock('user-1', { places: [visitedPlace('a')] }),
    ]);
    await release();
    await fireEvent.press(await screen.findByText('Try again'));
    await release();
    expect(await screen.findByTestId('map-preview')).toBeTruthy();
  });
});

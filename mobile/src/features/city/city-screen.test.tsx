import { fireEvent, screen, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { graphqlError, placeFixture } from '@/features/checkin/test-utils';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { CityPlacesDocument, CityDocument } from './city-operations';
import { CityScreen } from './city-screen';

let mockCode = '34';
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ cityCode: mockCode }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockCode = '34';
});

type Group = 'LANDMARKS' | 'HISTORIC_TOURIST' | 'OTHER';

const badge = {
  __typename: 'BadgeSummary' as const,
  id: 'badge-34',
  code: 'CITY_34',
  name: 'Istanbul Explorer',
  group: 'CITY' as const,
  tier: 'GOLD' as const,
  artworkKey: 'city-34',
  rewardPoints: 300,
};

function cityData(overrides: Record<string, unknown> = {}, counts = [3, 1, 40]) {
  return {
    __typename: 'City' as const,
    code: '34',
    name: 'Istanbul',
    provinceCode: '34',
    countryCode: 'TR',
    placesCount: counts.reduce((sum, count) => sum + count, 0),
    badge: null,
    placeGroups: (['LANDMARKS', 'HISTORIC_TOURIST', 'OTHER'] as Group[]).map((group, index) => ({
      __typename: 'CityPlaceGroupInfo' as const,
      group,
      placesCount: counts[index],
    })),
    ...overrides,
  };
}

const cityMock = (overrides: Record<string, unknown> = {}, counts?: number[], code = '34') => ({
  request: { query: CityDocument, variables: { code } },
  result: { data: { city: cityData(overrides, counts) } },
});

const placesMock = (
  group: Group,
  places: ReturnType<typeof placeFixture>[],
  next: string | null = null,
  options: { after?: string; code?: string; response?: Record<string, unknown> } = {},
) => ({
  request: {
    query: CityPlacesDocument,
    variables: {
      code: options.code ?? '34',
      group,
      ...(options.after ? { after: options.after } : {}),
    },
  },
  result: {
    data: {
      city: {
        __typename: 'City' as const,
        code: options.code ?? '34',
        places: {
          __typename: 'PlaceConnection' as const,
          edges: places.map((node) => ({
            __typename: 'PlaceEdge' as const,
            cursor: `cursor-${node.id}`,
            node,
          })),
          pageInfo: {
            __typename: 'PageInfo' as const,
            hasNextPage: next !== null,
            endCursor: next,
          },
        },
      },
    },
  },
  ...options.response,
});

const landmark = (id: string) => placeFixture(id, { name: `Landmark ${id}` });

describe('city page: content', () => {
  it('shows the name, the country, the groups with counts and the places of the first group', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [cityMock(), placesMock('LANDMARKS', [landmark('l1'), landmark('l2')])] as never,
    });
    expect(screen.getByTestId('city-skeleton')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('Istanbul')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('Landmark l1')).toBeTruthy();
    expect(screen.getByText('Türkiye')).toBeTruthy();
    expect(within(screen.getByTestId('city-places-count')).getByText('44 places')).toBeTruthy();
    expect(screen.getByText('Landmarks (3)')).toBeTruthy();
    expect(screen.getByText('Historic and tourist (1)')).toBeTruthy();
    expect(screen.getByText('Other places (40)')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('city-place-l1'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('l1'));
  });

  it('starts at the first group that has places', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [
        cityMock({}, [0, 0, 2]),
        placesMock('OTHER', [placeFixture('o1', { name: 'Corner cafe' })]),
      ] as never,
    });
    await view.release();
    await screen.findByText('Istanbul');
    await view.release();
    expect(await screen.findByText('Corner cafe')).toBeTruthy();
  });

  it('switches groups and pages the places of a group', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [
        cityMock(),
        placesMock('LANDMARKS', [landmark('l1')]),
        placesMock('OTHER', [placeFixture('o1', { name: 'Corner cafe' })], 'cursor-o1'),
        placesMock('OTHER', [placeFixture('o2', { name: 'Fish market' })], null, {
          after: 'cursor-o1',
        }),
      ] as never,
    });
    await view.release();
    await screen.findByText('Istanbul');
    await view.release();
    await screen.findByText('Landmark l1');

    await fireEvent.press(screen.getByTestId('city-group-OTHER'));
    await view.release();
    expect(await screen.findByText('Corner cafe')).toBeTruthy();
    expect(screen.queryByText('Landmark l1')).toBeNull();

    await fireEvent.press(screen.getByTestId('city-places-more'));
    await view.release();
    expect(await screen.findByText('Fish market')).toBeTruthy();
    expect(screen.getByText('Corner cafe')).toBeTruthy();
    expect(screen.queryByTestId('city-places-more')).toBeNull();
  });

  it('says so when a group has no places', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [
        cityMock({}, [1, 0, 0]),
        placesMock('LANDMARKS', [landmark('l1')]),
        placesMock('OTHER', []),
      ] as never,
    });
    await view.release();
    await screen.findByText('Istanbul');
    await view.release();
    await screen.findByText('Landmark l1');
    await fireEvent.press(screen.getByTestId('city-group-OTHER'));
    await view.release();
    expect(await screen.findByTestId('city-places-empty')).toBeTruthy();
  });
});

describe('city page: the badge area', () => {
  it('says plainly that there is no badge yet while the server returns none', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [cityMock(), placesMock('LANDMARKS', [])] as never,
    });
    await view.release();
    expect(await screen.findByTestId('city-badge-none')).toBeTruthy();
    expect(screen.getByText('No badge for this city yet')).toBeTruthy();
  });

  it('shows the badge the server returns and opens it', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [cityMock({ badge }), placesMock('LANDMARKS', [])] as never,
    });
    await view.release();
    expect(await screen.findByText('Istanbul Explorer')).toBeTruthy();
    expect(screen.queryByTestId('city-badge-none')).toBeNull();
    await fireEvent.press(screen.getByTestId('city-badge'));
    expect(router.push).toHaveBeenLastCalledWith(routes.badge('badge-34'));
  });
});

describe('city page: failure states', () => {
  it('shows a not-found state for an unknown city', async () => {
    mockCode = 'XX';
    const view = await renderWithApi(<CityScreen />, {
      mocks: [
        {
          request: { query: CityDocument, variables: { code: 'XX' } },
          result: graphqlError('NOT_FOUND'),
        },
      ] as never,
    });
    await view.release();
    expect(await screen.findByTestId('city-gone')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Search' }));
    expect(router.push).toHaveBeenLastCalledWith(routes.search());
  });

  it('shows an error with a safe retry', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [
        {
          request: { query: CityDocument, variables: { code: '34' } },
          result: graphqlError('INTERNAL_ERROR'),
        },
        cityMock(),
        placesMock('LANDMARKS', [landmark('l1')]),
      ] as never,
    });
    await view.release();
    const error = await screen.findByTestId('city-error');
    await fireEvent.press(within(error).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Istanbul')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('Landmark l1')).toBeTruthy();
  });

  it('shows the offline panel when nothing could be loaded without a connection', async () => {
    const view = await renderWithApi(<CityScreen />, { mocks: [], offline: true });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });

  it('keeps the page and offers a retry when the places of a group fail', async () => {
    const view = await renderWithApi(<CityScreen />, {
      mocks: [
        cityMock(),
        placesMock('LANDMARKS', [], null, { response: { result: graphqlError('INTERNAL_ERROR') } }),
        placesMock('LANDMARKS', [landmark('l1')]),
      ] as never,
    });
    await view.release();
    await screen.findByText('Istanbul');
    await view.release();
    const error = await screen.findByTestId('city-places-error');
    expect(screen.getByText('Landmarks (3)')).toBeTruthy();
    await fireEvent.press(within(error).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Landmark l1')).toBeTruthy();
  });
});

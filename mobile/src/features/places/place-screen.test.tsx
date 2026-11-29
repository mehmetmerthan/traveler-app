import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { graphqlError, placeFixture, userFixture } from '@/features/checkin/test-utils';
import { photo, renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { PlaceScreen } from './place-screen';
import { PlaceCheckInsDocument, PlaceDetailDocument } from './places-operations';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ placeId: 'place-1' }),
  useFocusEffect: jest.fn(),
}));

beforeEach(() => jest.clearAllMocks());

const badge = {
  __typename: 'BadgeSummary' as const,
  id: 'badge-1',
  code: 'LANDMARK_GALATA',
  name: 'Galata Keeper',
  group: 'LANDMARK' as const,
  tier: 'SPECIAL' as const,
  artworkKey: 'landmark-galata',
  rewardPoints: 250,
};

/** The `PlaceDetail` data of a place; override any field. */
function detailData(overrides: Record<string, unknown> = {}) {
  return {
    place: {
      ...placeFixture('place-1'),
      provinceCode: '34',
      photo: null,
      grantsBadge: false,
      obtainableBadges: [] as object[],
      viewerVisitCount: 0,
      viewerFirstVisitAt: null,
      viewerLastVisitAt: null,
      ...overrides,
    },
  };
}
const detailMock = (overrides: Record<string, unknown> = {}) => ({
  request: { query: PlaceDetailDocument, variables: { id: 'place-1' } },
  result: { data: detailData(overrides) },
});

function checkIn(id: string, overrides: Record<string, unknown> = {}) {
  return {
    __typename: 'CheckIn' as const,
    id,
    caption: `Caption of ${id}`,
    createdAt: '2026-11-20T10:00:00Z',
    editedAt: null,
    viewerCanEdit: false,
    viewerCanDelete: false,
    likeCount: 0,
    commentCount: 0,
    viewerHasLiked: false,
    place: placeFixture('place-1'),
    author: {
      __typename: 'User' as const,
      id: userFixture.id,
      username: userFixture.username,
      firstName: 'Ada',
      lastName: 'Lovelace',
      avatar: null,
    },
    photos: [] as object[],
    ...overrides,
  };
}

function page(ids: string[], next: string | null, variables: Record<string, unknown> = {}) {
  return {
    request: {
      query: PlaceCheckInsDocument,
      variables: { placeId: 'place-1', ...variables },
    },
    result: {
      data: {
        placeCheckIns: {
          __typename: 'CheckInConnection' as const,
          edges: ids.map((id) => ({
            __typename: 'CheckInEdge' as const,
            cursor: `cursor-${id}`,
            node: checkIn(id),
          })),
          pageInfo: {
            __typename: 'PageInfo' as const,
            hasNextPage: next !== null,
            endCursor: next,
          },
        },
      },
    },
  };
}

describe('place detail: states', () => {
  it('shows a skeleton while loading, then the place the viewer has never visited', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock(), page([], null)] as never,
    });
    expect(screen.getByTestId('place-skeleton')).toBeTruthy();
    expect(screen.queryByTestId('place-name')).toBeNull();

    await release();

    expect(await screen.findByTestId('place-name')).toHaveTextContent('Galata Tower');
    expect(screen.queryByTestId('place-skeleton')).toBeNull();
    expect(screen.getByTestId('place-category')).toHaveTextContent(/Monument/);
    expect(screen.getByTestId('place-address')).toHaveTextContent('Bereketzade, Galata Kulesi');
    expect(screen.getByTestId('place-region')).toHaveTextContent(/Beyoğlu, Istanbul/);
    // No photo: the designed fallback, never a broken image.
    expect(screen.getByTestId('place-photo-fallback')).toBeTruthy();
    expect(screen.queryByTestId('place-photo')).toBeNull();
    // Never visited.
    expect(screen.getByTestId('place-never-visited')).toBeTruthy();
    expect(screen.getByText("You haven't been here yet")).toBeTruthy();
    expect(screen.queryByTestId('place-first-visit')).toBeNull();
    // The map preview sits at the place and is not interactive.
    expect(screen.getByTestId('place-map')).toBeTruthy();
    expect(screen.getAllByTestId('native-map-marker')).toHaveLength(1);
    expect(screen.getByTestId('place-map').props.pointerEvents).toBe('none');
  });

  it('shows the visit count with the first and last visit, the photo and its attribution', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock({
          viewerVisitCount: 3,
          viewerFirstVisitAt: '2026-03-05T10:00:00Z',
          viewerLastVisitAt: '2026-11-20T10:00:00Z',
          photo: {
            __typename: 'PlacePhoto',
            url: 'https://photos.example.com/galata.jpg',
            attribution: 'Photo: Example Commons',
          },
        }),
        page([], null),
      ] as never,
    });
    await release();

    expect(await screen.findByTestId('place-visit-title')).toHaveTextContent('Visited 3 times');
    expect(screen.getByTestId('place-first-visit')).toHaveTextContent(/Mar.*2026/);
    expect(screen.getByTestId('place-last-visit')).toHaveTextContent(/Nov.*2026/);
    expect(screen.queryByTestId('place-never-visited')).toBeNull();
    expect(screen.getByTestId('place-photo')).toBeTruthy();
    expect(screen.getByTestId('place-photo-attribution')).toHaveTextContent(
      'Photo: Example Commons',
    );
    expect(screen.queryByTestId('place-photo-fallback')).toBeNull();
  });

  it('says "once" for a single visit', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock({
          viewerVisitCount: 1,
          viewerFirstVisitAt: '2026-03-05T10:00:00Z',
          viewerLastVisitAt: '2026-03-05T10:00:00Z',
        }),
        page([], null),
      ] as never,
    });
    await release();
    expect(await screen.findByTestId('place-visit-title')).toHaveTextContent('Visited once');
  });

  it('opens the check-in flow for this place', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock(), page([], null)] as never,
    });
    await release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Check in here' }));
    expect(router.push).toHaveBeenCalledWith(routes.compose('place-1'));
  });

  it('explains a place that is gone and retries safely', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        { request: detailMock().request, result: graphqlError('PLACE_NOT_FOUND') },
        page([], null),
        detailMock(),
        page([], null),
      ] as never,
    });
    await release();

    expect(await screen.findByText('We could not find this place.')).toBeTruthy();
    expect(screen.queryByTestId('place-name')).toBeNull();

    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('place-name')).toHaveTextContent('Galata Tower');
  });

  it('shows the offline panel when nothing could be loaded without a connection', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, { mocks: [], offline: true });
    await release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
    expect(screen.queryByTestId('place-name')).toBeNull();
  });
});

describe('place detail: obtainable badges', () => {
  it('is prominent when the place grants a badge, also without names (before Phase 5)', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock({ grantsBadge: true }), page([], null)] as never,
    });
    await release();
    expect(await screen.findByTestId('place-badges-grants')).toBeTruthy();
    expect(screen.getByText('A badge can be earned here')).toBeTruthy();
    expect(screen.getByText('A valid check-in here can earn you a badge.')).toBeTruthy();
    expect(screen.queryByTestId('place-badges-none')).toBeNull();
  });

  it('is a quiet line when no badge is linked', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock({ grantsBadge: false }), page([], null)] as never,
    });
    await release();
    expect(await screen.findByTestId('place-badges-none')).toBeTruthy();
    expect(screen.getByText('No badge is linked to this place right now.')).toBeTruthy();
    expect(screen.queryByTestId('place-badges-grants')).toBeNull();
  });

  it('lists the badges the server names with tier and reward', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock({ grantsBadge: true, obtainableBadges: [badge] }),
        page([], null),
      ] as never,
    });
    await release();
    const line = await screen.findByTestId('place-badge-badge-1');
    expect(within(line).getByText('Galata Keeper')).toBeTruthy();
    expect(within(line).getByText('+250 points')).toBeTruthy();
    expect(within(line).getByText('Special')).toBeTruthy();
    // The medal glyph was replaced by the badge artwork (this key is unknown: the group default).
    expect(
      within(line).getByTestId('place-badge-art-badge-1', { includeHiddenElements: true }),
    ).toBeTruthy();
    expect(screen.getByText('A valid check-in here can earn one of these badges.')).toBeTruthy();
  });

  it('lists badges of a place that does not grant a landmark badge', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock({
          grantsBadge: false,
          obtainableBadges: [{ ...badge, tier: 'SOMETHING_NEW' }],
        }),
        page([], null),
      ] as never,
    });
    await release();
    expect(await screen.findByTestId('place-badges-list')).toBeTruthy();
    expect(screen.getByText('Galata Keeper')).toBeTruthy();
    // An unknown tier shows no tier tag instead of a broken label.
    expect(screen.queryByText('Special')).toBeNull();
  });
});

describe('place detail: check-ins', () => {
  it('shows each check-in with author, caption and a way to open it', async () => {
    const withPhoto = {
      ...page(['c1'], null),
      result: {
        data: {
          placeCheckIns: {
            ...page(['c1'], null).result.data.placeCheckIns,
            edges: [
              {
                __typename: 'CheckInEdge',
                cursor: 'cursor-c1',
                node: checkIn('c1', { photos: [photo('p1'), photo('p2')] }),
              },
            ],
          },
        },
      },
    };
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock(), withPhoto] as never,
    });
    expect(screen.queryByTestId('place-check-in-c1')).toBeNull();
    await release();

    const item = await screen.findByTestId('place-check-in-c1');
    expect(within(item).getByText('Ada Lovelace')).toBeTruthy();
    expect(within(item).getByText('Caption of c1')).toBeTruthy();
    await fireEvent(screen.getByTestId('place-check-in-c1-photos'), 'layout', {
      nativeEvent: { layout: { x: 0, y: 0, width: 300, height: 225 } },
    });
    // Two photos: a carousel of tappable photos; the place line is left out (this is the place).
    expect(screen.getByTestId('place-check-in-c1-photos-photo-0')).toBeTruthy();
    expect(screen.queryByTestId('place-check-in-c1-place')).toBeNull();
    await fireEvent.press(screen.getByTestId('place-check-in-c1-open'));
    expect(router.push).toHaveBeenCalledWith(routes.checkIn('c1'));
  });

  it('shows an empty state when the viewer may see no check-ins', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock(), page([], null)] as never,
    });
    await release();
    expect(await screen.findByTestId('place-check-ins-empty')).toBeTruthy();
    expect(screen.getByText('No check-ins to show yet')).toBeTruthy();
    expect(screen.queryByTestId('place-check-ins-more')).toBeNull();
  });

  it('keeps the place when the list fails and retries just the list', async () => {
    const failing = { request: page([], null).request, result: graphqlError('INTERNAL_ERROR') };
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [detailMock(), failing, page(['c1'], null)] as never,
    });
    await release();

    expect(await screen.findByTestId('place-check-ins-error')).toBeTruthy();
    expect(screen.getByTestId('place-name')).toHaveTextContent('Galata Tower');

    await fireEvent.press(
      within(screen.getByTestId('place-check-ins-error')).getByRole('button', {
        name: 'Try again',
      }),
    );
    await release();
    expect(await screen.findByTestId('place-check-in-c1')).toBeTruthy();
    expect(screen.queryByTestId('place-check-ins-error')).toBeNull();
  });
});

describe('place detail: pagination', () => {
  it('loads the next page on demand and stops when there is none', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock(),
        page(['c1', 'c2'], 'cursor-c2'),
        page(['c3'], null, { after: 'cursor-c2' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('place-check-in-c2');
    expect(screen.queryByTestId('place-check-in-c3')).toBeNull();

    await fireEvent.press(screen.getByTestId('place-check-ins-more'));
    // The request is held: the page shows it is loading, the loaded items stay.
    expect(await screen.findByTestId('place-check-ins-more-loading')).toBeTruthy();
    expect(screen.getByTestId('place-check-in-c1')).toBeTruthy();
    await release();

    expect(await screen.findByTestId('place-check-in-c3')).toBeTruthy();
    expect(screen.getByTestId('place-check-in-c1')).toBeTruthy();
    expect(screen.queryByTestId('place-check-ins-more')).toBeNull();
    expect(screen.queryByTestId('place-check-ins-more-loading')).toBeNull();
  });

  it('loads the next page when the list is scrolled to its end, once at a time', async () => {
    const { release, gate } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock(),
        page(['c1'], 'cursor-c1'),
        page(['c2'], null, { after: 'cursor-c1' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('place-check-in-c1');

    const list = screen.getByTestId('place-list');
    await fireEvent(list, 'endReached');
    await fireEvent(list, 'endReached');
    expect(gate.held()).toBe(true);
    await release();
    expect(await screen.findByTestId('place-check-in-c2')).toBeTruthy();
    // A third event after the last page asks for nothing: the mock has no more answers.
    await fireEvent(list, 'endReached');
    expect(gate.held()).toBe(false);
  });

  it('shows a retry when a later page fails and keeps what is loaded', async () => {
    const failing = {
      request: page([], null, { after: 'cursor-c1' }).request,
      result: graphqlError('INTERNAL_ERROR'),
    };
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock(),
        page(['c1'], 'cursor-c1'),
        failing,
        page(['c2'], null, { after: 'cursor-c1' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('place-check-in-c1');

    await fireEvent.press(screen.getByTestId('place-check-ins-more'));
    await release();
    const notice = await screen.findByTestId('place-check-ins-more-error');
    expect(screen.getByTestId('place-check-in-c1')).toBeTruthy();

    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('place-check-in-c2')).toBeTruthy();
    expect(screen.queryByTestId('place-check-ins-more-error')).toBeNull();
  });

  it('pulls to refresh the place and the list together, back to the first page', async () => {
    const { release } = await renderWithApi(<PlaceScreen />, {
      mocks: [
        detailMock(),
        page(['c1'], 'cursor-c1'),
        detailMock({ viewerVisitCount: 2, viewerFirstVisitAt: '2026-03-05T10:00:00Z' }),
        page(['c0', 'c1'], null),
      ] as never,
    });
    await release();
    await screen.findByTestId('place-check-in-c1');
    expect(screen.getByTestId('place-never-visited')).toBeTruthy();

    const refresh = screen.getByTestId('place-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await release();

    await waitFor(() =>
      expect(screen.getByTestId('place-visit-title')).toHaveTextContent(/twice|2/),
    );
    expect(await screen.findByTestId('place-check-in-c0')).toBeTruthy();
  });
});

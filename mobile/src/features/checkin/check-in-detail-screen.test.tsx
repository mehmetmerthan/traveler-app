import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { PlaceCheckInsDocument } from '@/features/places/places-operations';
import { OwnProfileDocument } from '@/features/profile/profile-operations';
import { ownProfileData, photo, renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { CheckInDetailScreen } from './check-in-detail-screen';
import { CheckInDocument, DeleteCheckInDocument, UserCheckInsDocument } from './checkin-operations';
import { quietConversationMocks } from '@/features/social/test-utils';

import { checkInFixture, connectionFixture, graphqlError, userFixture } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  // The header buttons a screen asks for are rendered, so the tests can use them.
  Stack: {
    Screen: ({ options }: { options?: { headerRight?: () => unknown } }) =>
      (options?.headerRight?.() ?? null) as never,
  },
  useLocalSearchParams: () => ({}),
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const detailMock = (overrides: Record<string, unknown> = {}) => ({
  request: { query: CheckInDocument, variables: { id: 'c1' } },
  result: { data: { checkIn: checkInFixture('c1', overrides) } },
});

describe('check-in detail: content', () => {
  it('shows a skeleton, then the full card with the place and the author as links', async () => {
    const { release } = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [
        detailMock({ photos: [photo('p1')], editedAt: '2026-11-21T09:00:00Z' }),
        ...quietConversationMocks(),
      ] as never,
    });
    expect(screen.getByTestId('screen-checkInDetail')).toBeTruthy();
    expect(screen.getByTestId('check-in-skeleton')).toBeTruthy();

    await release();
    expect(await screen.findByTestId('check-in-card')).toBeTruthy();
    expect(screen.queryByTestId('check-in-skeleton')).toBeNull();
    expect(screen.getByTestId('check-in-card-caption')).toHaveTextContent('Caption of c1');
    expect(screen.getByTestId('check-in-card-edited')).toBeTruthy();
    expect(screen.getByTestId('check-in-card-photos-photo-0')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('check-in-card-place'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('place-1'));
    // The viewer's own check-in: the author link leads to the own profile tab.
    await fireEvent.press(screen.getByTestId('check-in-card-author-link'));
    expect(router.push).toHaveBeenLastCalledWith(routes.profile);
  });

  it("opens another traveler's profile from their check-in", async () => {
    const other = {
      ...checkInFixture('c1').author,
      id: 'user-9',
      firstName: 'Grace',
      lastName: 'Hopper',
    };
    const { release } = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [
        detailMock({ author: other, viewerCanEdit: false, viewerCanDelete: false }),
        ...quietConversationMocks(),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByTestId('check-in-card-author-link'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-9'));
  });
});

describe('check-in detail: likes', () => {
  const open = async (overrides: Record<string, unknown>) => {
    const view = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [detailMock(overrides), ...quietConversationMocks()] as never,
    });
    await view.release();
    await screen.findByTestId('check-in-card');
    return view;
  };

  it('shows the like control, the likes entry and the comment count from the server counters', async () => {
    await open({ likeCount: 12, commentCount: 40, viewerHasLiked: true });
    expect(screen.getByTestId('check-in-like').props.accessibilityLabel).toBe('Unlike');
    expect(within(screen.getByTestId('check-in-likers')).getByText('12 likes')).toBeTruthy();
    // The conversation is empty here, but the counter is the server's: it is never counted from the list.
    expect(screen.getByTestId('check-in-comment-count')).toHaveTextContent('40');
  });

  it('opens the likers list from the likes entry', async () => {
    await open({ likeCount: 2 });
    await fireEvent.press(screen.getByTestId('check-in-likers'));
    expect(router.push).toHaveBeenLastCalledWith(routes.checkInLikers('c1'));
  });

  it('offers no likers entry when nobody liked the check-in', async () => {
    await open({ likeCount: 0 });
    expect(screen.queryByTestId('check-in-likers')).toBeNull();
    expect(screen.getByTestId('check-in-no-likes')).toBeTruthy();
    expect(screen.getByTestId('check-in-like').props.accessibilityLabel).toBe('Like');
  });
});

describe('check-in detail: controls follow the server', () => {
  const open = async (overrides: Record<string, unknown>) => {
    const view = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [detailMock(overrides), ...quietConversationMocks()] as never,
    });
    await view.release();
    await screen.findByTestId('check-in-card');
    if (view.gate.held()) await view.release(); // the conversation asks for its comments and rules
    return view;
  };

  it('shows edit and delete when the server grants both, and no report entry', async () => {
    await open({ viewerCanEdit: true, viewerCanDelete: true });
    expect(screen.getByTestId('check-in-edit')).toBeTruthy();
    expect(screen.getByTestId('check-in-delete')).toBeTruthy();
    expect(screen.queryByTestId('check-in-more')).toBeNull();
  });

  it('shows neither when the server grants neither, and offers to report instead', async () => {
    await open({ viewerCanEdit: false, viewerCanDelete: false });
    expect(screen.queryByTestId('check-in-owner-actions')).toBeNull();
    expect(screen.queryByTestId('check-in-edit')).toBeNull();
    expect(screen.queryByTestId('check-in-delete')).toBeNull();

    await fireEvent.press(screen.getByTestId('check-in-more'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Report' }));
    expect(router.push).toHaveBeenLastCalledWith(routes.report('CHECKIN', 'c1'));
  });

  it('follows each flag on its own, never inferring one from the other', async () => {
    await open({ viewerCanEdit: false, viewerCanDelete: true });
    expect(screen.queryByTestId('check-in-edit')).toBeNull();
    expect(screen.getByTestId('check-in-delete')).toBeTruthy();
  });

  it('opens the edit screen', async () => {
    await open({});
    await fireEvent.press(screen.getByTestId('check-in-edit'));
    expect(router.push).toHaveBeenLastCalledWith(routes.checkInEdit('c1'));
  });
});

describe('check-in detail: states', () => {
  it('shows a designed "not available" state when the check-in is deleted or hidden', async () => {
    const { release } = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [
        {
          request: { query: CheckInDocument, variables: { id: 'c1' } },
          result: graphqlError('NOT_FOUND'),
        },
      ] as never,
    });
    await release();
    expect(await screen.findByTestId('check-in-gone')).toBeTruthy();
    expect(screen.getByText('This check-in is not available')).toBeTruthy();
    expect(screen.queryByTestId('check-in-card')).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Go back' }));
    expect(router.back).toHaveBeenCalled();
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [
        {
          request: { query: CheckInDocument, variables: { id: 'c1' } },
          result: graphqlError('INTERNAL_ERROR'),
        },
        detailMock(),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('check-in-card')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const { release } = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [],
      offline: true,
    });
    await release().catch(() => undefined);
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });
});

describe('check-in detail: delete (CHK-15, CHK-17)', () => {
  const deleteMock = (response: object = {}) => ({
    request: { query: DeleteCheckInDocument, variables: { input: { checkInId: 'c1' } } },
    result: {
      data: {
        deleteCheckIn: {
          __typename: 'DeleteCheckInPayload',
          success: true,
          user: { ...userFixture, checkInsCount: 58, uniquePlacesCount: 41, totalPoints: 1100 },
        },
      },
    },
    ...response,
  });

  async function openWithCachedLists(mocks: object[]) {
    const view = await renderWithApi(<CheckInDetailScreen checkInId="c1" />, {
      mocks: [detailMock(), ...quietConversationMocks(), ...mocks] as never,
    });
    // The lists the viewer came from are in the cache: the journal, the place list and the profile.
    const page = connectionFixture([checkInFixture('c2'), checkInFixture('c1')], 'cursor-c1');
    view.client.writeQuery({
      query: UserCheckInsDocument,
      variables: { userId: 'user-1' },
      data: { userCheckIns: page },
    });
    view.client.writeQuery({
      query: PlaceCheckInsDocument,
      variables: { placeId: 'place-1' },
      data: { placeCheckIns: page },
    });
    view.client.writeQuery({ query: OwnProfileDocument, data: ownProfileData() as never });
    await view.release();
    await screen.findByTestId('check-in-card');
    if (view.gate.held()) await view.release(); // the conversation asks for its comments and rules
    return view;
  }

  const idsIn = (client: Awaited<ReturnType<typeof openWithCachedLists>>['client']) => ({
    journal: client
      .readQuery({ query: UserCheckInsDocument, variables: { userId: 'user-1' } })
      ?.userCheckIns.edges.map((edge) => edge.node.id),
    place: client
      .readQuery({ query: PlaceCheckInsDocument, variables: { placeId: 'place-1' } })
      ?.placeCheckIns.edges.map((edge) => edge.node.id),
  });

  it('asks first, and does nothing when the user keeps the check-in', async () => {
    const view = await openWithCachedLists([deleteMock()]);
    await fireEvent.press(screen.getByTestId('check-in-delete'));
    const dialog = await screen.findByTestId('check-in-delete-dialog');
    expect(within(dialog).getByText('Delete this check-in?')).toBeTruthy();

    await fireEvent.press(within(dialog).getByRole('button', { name: 'Keep it' }));
    expect(view.gate.held()).toBe(false);
    expect(idsIn(view.client)).toEqual({ journal: ['c2', 'c1'], place: ['c2', 'c1'] });
    expect(router.back).not.toHaveBeenCalled();
  });

  it('deletes: leaves the screen, drops the check-in from every list and updates the counters', async () => {
    const view = await openWithCachedLists([deleteMock()]);
    await fireEvent.press(screen.getByTestId('check-in-delete'));
    const dialog = await screen.findByTestId('check-in-delete-dialog');
    await fireEvent.press(within(dialog).getByRole('button', { name: 'Delete' }));

    // While the request is held the dialog shows busy and nothing else happens.
    expect(router.back).not.toHaveBeenCalled();
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));

    expect(idsIn(view.client)).toEqual({ journal: ['c2'], place: ['c2'] });
    const me = view.client.readQuery({ query: OwnProfileDocument })?.me.profile;
    expect(me?.checkInsCount).toBe(58);
    expect(me?.totalPoints).toBe(1100);
    expect(await screen.findByText('Check-in deleted')).toBeTruthy();
  });

  it('forgets the deleted check-in once the screen is gone, so a stale link cannot show it', async () => {
    const view = await openWithCachedLists([deleteMock()]);
    await fireEvent.press(screen.getByTestId('check-in-delete'));
    await fireEvent.press(
      within(await screen.findByTestId('check-in-delete-dialog')).getByRole('button', {
        name: 'Delete',
      }),
    );
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalled());

    const stored = () => (view.client.cache.extract() as Record<string, unknown>)['CheckIn:c1'];
    expect(stored()).toBeDefined();
    await view.unmount();
    expect(stored()).toBeUndefined();
  });

  it('keeps everything and says why when the server refuses, then succeeds on retry', async () => {
    const view = await openWithCachedLists([
      deleteMock({ result: graphqlError('INTERNAL_ERROR') }),
      deleteMock(),
    ]);
    await fireEvent.press(screen.getByTestId('check-in-delete'));
    await fireEvent.press(
      within(await screen.findByTestId('check-in-delete-dialog')).getByRole('button', {
        name: 'Delete',
      }),
    );
    await view.release();

    expect(await screen.findByTestId('check-in-delete-error')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
    expect(idsIn(view.client)).toEqual({ journal: ['c2', 'c1'], place: ['c2', 'c1'] });

    await fireEvent.press(
      within(screen.getByTestId('check-in-delete-dialog')).getByRole('button', { name: 'Delete' }),
    );
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
    expect(idsIn(view.client).journal).toEqual(['c2']);
  });

  it('answers a refusal for a check-in that is not the viewer’s without leaving', async () => {
    const view = await openWithCachedLists([deleteMock({ result: graphqlError('FORBIDDEN') })]);
    await fireEvent.press(screen.getByTestId('check-in-delete'));
    await fireEvent.press(
      within(await screen.findByTestId('check-in-delete-dialog')).getByRole('button', {
        name: 'Delete',
      }),
    );
    await view.release();
    expect(await screen.findByText('You are not allowed to do that.')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
  });
});

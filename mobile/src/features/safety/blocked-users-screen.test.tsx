import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';

import { renderWithApi } from '@/features/profile/test-utils';

import { BlockedUsersScreen } from './blocked-users-screen';
import { BlockedUsersDocument, UnblockUserDocument } from './safety-operations';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useFocusEffect: jest.fn(),
}));

beforeEach(() => jest.clearAllMocks());

const person = (id: string) => ({
  __typename: 'BlockedUser' as const,
  id,
  username: `user_${id}`,
  firstName: 'Grace',
  lastName: `Hopper ${id}`,
  avatar: null,
  blockedAt: '2026-11-28T10:00:00Z',
});

const page = (ids: string[], next: string | null) => ({
  __typename: 'BlockedUserConnection' as const,
  edges: ids.map((id) => ({
    __typename: 'BlockedUserEdge' as const,
    cursor: `cursor-${id}`,
    node: person(id),
  })),
  pageInfo: { __typename: 'PageInfo' as const, hasNextPage: next !== null, endCursor: next },
});

const listMock = (ids: string[], next: string | null = null, after?: string, response = {}) => ({
  request: { query: BlockedUsersDocument, variables: after ? { after } : {} },
  result: { data: { blockedUsers: page(ids, next) } },
  ...response,
});

const failure = (code: string) => ({ errors: [{ message: code, extensions: { code } }] });

const unblockMock = (id: string, response: object = {}) => ({
  request: { query: UnblockUserDocument, variables: { input: { userId: id } } },
  result: {
    data: {
      unblockUser: {
        __typename: 'BlockPayload',
        userId: id,
        isBlocked: false,
        viewer: { __typename: 'User', id: 'user-1', followersCount: 12, followingCount: 7 },
      },
    },
  },
  ...response,
});

const rows = () => screen.queryAllByTestId(/^blocked-b\d+$/).map((row) => row.props.testID);

describe('blocked users: list', () => {
  it('shows a skeleton, then each blocked person with basic identity and an Unblock button', async () => {
    const view = await renderWithApi(<BlockedUsersScreen />, {
      mocks: [listMock(['b1', 'b2'])] as never,
    });
    expect(screen.getByTestId('screen-settingsBlocked')).toBeTruthy();
    expect(screen.getByTestId('blocked-skeleton')).toBeTruthy();
    await view.release();
    await screen.findByTestId('blocked-b1');
    expect(rows()).toEqual(['blocked-b1', 'blocked-b2']);
    expect(screen.getByText('Grace Hopper b1')).toBeTruthy();
    expect(screen.getByText('@user_b1')).toBeTruthy();
    expect(screen.getByTestId('blocked-intro')).toBeTruthy();
    // Each button names its person for assistive technology.
    expect(screen.getByRole('button', { name: 'Unblock Grace Hopper b2' })).toBeTruthy();
    // A blocked person has no profile to open.
    expect(screen.queryByTestId('blocked-b1-open')).toBeNull();
  });

  it('says nobody is blocked when the list is empty', async () => {
    const view = await renderWithApi(<BlockedUsersScreen />, { mocks: [listMock([])] as never });
    await view.release();
    expect(await screen.findByTestId('blocked-empty')).toBeTruthy();
    expect(screen.getByText('No blocked users')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<BlockedUsersScreen />, {
      mocks: [
        listMock([], null, undefined, { result: failure('INTERNAL_ERROR') }),
        listMock(['b1']),
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('blocked-b1')).toBeTruthy();
  });

  it('pages: more people load on request and a failed page can be retried', async () => {
    const view = await renderWithApi(<BlockedUsersScreen />, {
      mocks: [
        listMock(['b1'], 'cursor-b1'),
        listMock([], null, 'cursor-b1', { result: failure('INTERNAL_ERROR') }),
        listMock(['b2'], null, 'cursor-b1'),
      ] as never,
    });
    await view.release();
    await screen.findByTestId('blocked-b1');
    await fireEvent.press(screen.getByTestId('blocked-more'));
    await view.release();
    expect(await screen.findByTestId('blocked-more-error')).toBeTruthy();
    await fireEvent.press(within(screen.getByTestId('blocked-more-error')).getByText('Try again'));
    await view.release();
    await waitFor(() => expect(rows()).toEqual(['blocked-b1', 'blocked-b2']));
    expect(screen.queryByTestId('blocked-more')).toBeNull();
  });
});

describe('blocked users: unblock', () => {
  const open = async (mocks: object[]) => {
    const view = await renderWithApi(<BlockedUsersScreen />, { mocks: mocks as never });
    await view.release();
    await screen.findByTestId('blocked-b1');
    return view;
  };

  it('asks first, and keeps the person blocked when the viewer cancels', async () => {
    const view = await open([listMock(['b1'])]);
    await fireEvent.press(screen.getByTestId('blocked-b1-unblock'));
    expect(await screen.findByText('Unblock Grace Hopper b1?')).toBeTruthy();
    expect(screen.getByText(/Follows that were removed are not brought back/)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Keep blocked' }));
    await waitFor(() => expect(screen.queryByText('Unblock Grace Hopper b1?')).toBeNull());
    expect(view.gate.held()).toBe(false);
    expect(rows()).toEqual(['blocked-b1']);
  });

  it('unblocks after confirmation: the row leaves the list and a toast confirms', async () => {
    const view = await open([listMock(['b1', 'b2']), unblockMock('b1')]);
    await fireEvent.press(screen.getByTestId('blocked-b1-unblock'));
    await screen.findByText('Unblock Grace Hopper b1?');
    await fireEvent.press(within(screen.getByTestId('unblock-dialog')).getByText('Unblock'));
    await view.release();
    await waitFor(() => expect(rows()).toEqual(['blocked-b2']));
    expect(await screen.findByText('Grace Hopper b1 is unblocked')).toBeTruthy();
    expect(screen.queryByText('Unblock Grace Hopper b1?')).toBeNull();
  });

  it('treats NOT_FOUND as "no longer available": the row leaves and nothing else is said', async () => {
    const view = await open([
      listMock(['b1', 'b2']),
      unblockMock('b1', { result: failure('NOT_FOUND') }),
    ]);
    await fireEvent.press(screen.getByTestId('blocked-b1-unblock'));
    await screen.findByText('Unblock Grace Hopper b1?');
    await fireEvent.press(within(screen.getByTestId('unblock-dialog')).getByText('Unblock'));
    await view.release();
    await waitFor(() => expect(rows()).toEqual(['blocked-b2']));
    expect(await screen.findByText('This person is no longer available')).toBeTruthy();
    expect(screen.queryByTestId('unblock-error')).toBeNull();
  });

  it('keeps the dialog open with a localized error for other failures and can retry', async () => {
    const view = await open([
      listMock(['b1']),
      unblockMock('b1', { result: failure('INTERNAL_ERROR') }),
      unblockMock('b1'),
    ]);
    await fireEvent.press(screen.getByTestId('blocked-b1-unblock'));
    await screen.findByText('Unblock Grace Hopper b1?');
    await fireEvent.press(within(screen.getByTestId('unblock-dialog')).getByText('Unblock'));
    await view.release();
    expect(await screen.findByTestId('unblock-error')).toHaveTextContent(/Something went wrong/);
    expect(rows()).toEqual(['blocked-b1']);
    await fireEvent.press(within(screen.getByTestId('unblock-dialog')).getByText('Unblock'));
    await view.release();
    await waitFor(() => expect(rows()).toEqual([]));
  });
});

describe('blocked users screen: offline', () => {
  it('says the device is offline, with a retry, when nothing is loaded', async () => {
    const view = await renderWithApi(<BlockedUsersScreen />, { mocks: [] as never, offline: true });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});

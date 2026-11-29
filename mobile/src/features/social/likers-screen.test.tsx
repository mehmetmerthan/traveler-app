import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { LikersScreen } from './likers-screen';
import { CheckInLikersDocument } from './social-operations';
import { graphqlError, peoplePage, personFixture } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(() => useSessionStore.setState({ status: 'loading', userId: null }));

const ids = (people: string[], next: string | null, variables: Record<string, unknown> = {}) => ({
  request: { query: CheckInLikersDocument, variables: { checkInId: 'c1', ...variables } },
  result: {
    data: {
      checkInLikers: peoplePage(
        people.map((id) => personFixture(id)),
        next,
      ),
    },
  },
});

const rows = () => screen.queryAllByTestId(/^liker-user-\d+$/).map((row) => row.props.testID);

describe('likers list', () => {
  it('shows a skeleton, then the people with avatar name, full name and @username', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [ids(['user-2', 'user-3'], null)] as never,
    });
    expect(screen.getByTestId('screen-likers')).toBeTruthy();
    expect(screen.getByTestId('likers-skeleton')).toBeTruthy();
    await release();
    await screen.findByTestId('liker-user-2');
    expect(rows()).toEqual(['liker-user-2', 'liker-user-3']);
    expect(
      within(screen.getByTestId('liker-user-2')).getByText('Grace Hopper user-2'),
    ).toBeTruthy();
    expect(within(screen.getByTestId('liker-user-2')).getByText('@user_user-2')).toBeTruthy();
    expect(screen.queryByTestId('likers-skeleton')).toBeNull();
  });

  it('opens a profile: the own tab for the viewer, the user screen for anyone else', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [ids(['user-1', 'user-2'], null)] as never,
    });
    await release();
    await fireEvent.press(await screen.findByTestId('liker-user-2-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-2'));
    await fireEvent.press(screen.getByTestId('liker-user-1-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.profile);
  });

  it('pages by cursor: "Show more" appends the next page, in order, once', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [
        ids(['user-2', 'user-3'], 'cursor-user-3'),
        ids(['user-4'], null, { after: 'cursor-user-3' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('liker-user-2');
    await fireEvent.press(screen.getByTestId('likers-more'));
    await release();
    await waitFor(() => expect(rows()).toEqual(['liker-user-2', 'liker-user-3', 'liker-user-4']));
    expect(screen.queryByTestId('likers-more')).toBeNull();
  });

  it('loads the next page when the list nears its end', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [
        ids(['user-2'], 'cursor-user-2'),
        ids(['user-3'], null, { after: 'cursor-user-2' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('liker-user-2');
    await act(async () => screen.getByTestId('likers-list').props.onEndReached());
    await release();
    await waitFor(() => expect(rows()).toEqual(['liker-user-2', 'liker-user-3']));
  });

  it('keeps the loaded people and offers a retry when the next page fails', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [
        ids(['user-2'], 'cursor-user-2'),
        {
          request: ids([], null, { after: 'cursor-user-2' }).request,
          result: graphqlError('INTERNAL_ERROR'),
        },
        ids(['user-3'], null, { after: 'cursor-user-2' }),
      ] as never,
    });
    await release();
    await screen.findByTestId('liker-user-2');
    await fireEvent.press(screen.getByTestId('likers-more'));
    await release();
    const notice = await screen.findByTestId('likers-more-error');
    expect(rows()).toEqual(['liker-user-2']);
    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await release();
    await waitFor(() => expect(rows()).toEqual(['liker-user-2', 'liker-user-3']));
  });

  it('has a designed empty state', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [ids([], null)] as never,
    });
    await release();
    expect(await screen.findByTestId('likers-empty')).toBeTruthy();
    expect(screen.getByText('No likes yet')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [
        { request: ids([], null).request, result: graphqlError('INTERNAL_ERROR') },
        ids(['user-2'], null),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('liker-user-2')).toBeTruthy();
  });

  it('shows the offline state when there is no connection and nothing is cached', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [],
      offline: true,
    });
    await release().catch(() => undefined);
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });

  it('says the check-in is not available when it was deleted or hidden', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [{ request: ids([], null).request, result: graphqlError('NOT_FOUND') }] as never,
    });
    await release();
    expect(await screen.findByTestId('likers-gone')).toBeTruthy();
    expect(screen.getByText('This check-in is not available')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Go back' }));
    expect(router.back).toHaveBeenCalled();
  });

  it('pulls to refresh back to the first page', async () => {
    const { release } = await renderWithApi(<LikersScreen checkInId="c1" />, {
      mocks: [ids(['user-2'], null), ids(['user-5', 'user-2'], null)] as never,
    });
    await release();
    await screen.findByTestId('liker-user-2');
    const refresh = screen.getByTestId('likers-list').props.refreshControl;
    await act(async () => refresh.props.onRefresh());
    await release();
    await waitFor(() => expect(rows()).toEqual(['liker-user-5', 'liker-user-2']));
  });
});

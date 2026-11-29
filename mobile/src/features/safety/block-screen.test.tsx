import { gql } from '@apollo/client';
import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { router } from 'expo-router';

import { checkInFixture, connectionFixture } from '@/features/checkin/test-utils';
import { HomeFeedDocument } from '@/features/feed/feed-operations';
import { renderWithApi } from '@/features/profile/test-utils';
import { UserProfileDocument } from '@/features/social/follow-operations';
import { otherUserFixture } from '@/features/social/test-utils';
import { routes } from '@/lib/routes';

import { BlockScreen } from './block-screen';
import { BlockUserDocument } from './safety-operations';

const UserCountsFragment = gql`
  fragment BlockTestCounts on User {
    id
    followersCount
    followingCount
  }
`;

let mockParams: Record<string, string> = { userId: 'user-9' };
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => mockParams,
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockParams = { userId: 'user-9' };
});

const failure = (code: string) => ({
  errors: [{ message: code, extensions: { code } }],
});

const blockMock = (response: object = {}) => ({
  request: { query: BlockUserDocument, variables: { input: { userId: 'user-9' } } },
  result: {
    data: {
      blockUser: {
        __typename: 'BlockPayload',
        userId: 'user-9',
        isBlocked: true,
        viewer: { __typename: 'User', id: 'user-1', followersCount: 11, followingCount: 6 },
      },
    },
  },
  ...response,
});

const author = (id: string) => ({
  __typename: 'User' as const,
  id,
  username: `user_${id}`,
  firstName: 'Grace',
  lastName: 'Hopper',
  avatar: null,
});

async function open(mocks: object[] = [], withProfile = true) {
  const view = await renderWithApi(<BlockScreen />, { mocks: mocks as never });
  if (withProfile) {
    view.client.writeQuery({
      query: UserProfileDocument,
      variables: { userId: 'user-9' },
      data: {
        user: otherUserFixture('user-9', { firstName: 'Grace', lastName: 'Hopper' }),
      } as never,
    });
  }
  return view;
}

describe('block confirmation', () => {
  it('names the person and states every effect before anything is sent', async () => {
    await open();
    expect(await screen.findByText('Block Grace Hopper?')).toBeTruthy();
    const effects = screen.getByTestId('block-effects');
    expect(effects).toHaveTextContent(/cannot find or see your profile/);
    expect(effects).toHaveTextContent(/Follows and follow requests between you are removed/);
    expect(effects).toHaveTextContent(/will not see each other/);
    expect(effects).toHaveTextContent(/unblock them any time in Settings/);
    expect(screen.getByTestId('block-report-hint')).toBeTruthy();
    expect(screen.queryByTestId('block-error')).toBeNull();
  });

  it('uses generic wording when the profile is not cached', async () => {
    await open([], false);
    expect(screen.getByText('Block this person?')).toBeTruthy();
  });

  it('cancels without sending a request', async () => {
    const view = await open([blockMock()]);
    await fireEvent.press(screen.getByTestId('block-cancel'));
    expect(router.back).toHaveBeenCalledTimes(1);
    expect(view.gate.held()).toBe(false);
  });

  it('offers Report first, which opens the report dialog for that user', async () => {
    await open();
    await fireEvent.press(screen.getByTestId('block-report'));
    expect(router.replace).toHaveBeenCalledWith(routes.report('USER', 'user-9'));
  });
});

describe('blocking', () => {
  it('blocks, leaves the blocked profile and takes their content out of the cached lists', async () => {
    const view = await open([blockMock()]);
    view.client.writeQuery({
      query: HomeFeedDocument,
      data: {
        homeFeed: connectionFixture(
          [
            checkInFixture('c-blocked', { author: author('user-9') }),
            checkInFixture('c-other', { author: author('user-4') }),
          ],
          null,
        ),
      } as never,
    });
    view.client.cache.writeFragment({
      id: 'User:user-1',
      fragment: UserCountsFragment,
      data: { __typename: 'User', id: 'user-1', followersCount: 12, followingCount: 7 },
    });

    await screen.findByText('Block Grace Hopper?');
    await fireEvent.press(screen.getByTestId('block-confirm'));
    expect(screen.getByTestId('block-confirm').props.accessibilityState.busy).toBe(true);
    await view.release();

    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(2));
    expect(
      view.client.readQuery({ query: HomeFeedDocument })?.homeFeed.edges.map((e) => e.node.id),
    ).toEqual(['c-other']);
    expect(
      view.client.readQuery({ query: UserProfileDocument, variables: { userId: 'user-9' } }),
    ).toBeNull();
    // The viewer's counts come from the payload (follows between the two were removed).
    expect(
      view.client.cache.readFragment({ id: 'User:user-1', fragment: UserCountsFragment }),
    ).toEqual(expect.objectContaining({ followersCount: 11, followingCount: 6 }));
    expect(await screen.findByText('Grace Hopper is blocked')).toBeTruthy();
  });

  it('presses Block once even when tapped twice', async () => {
    const view = await open([blockMock()]);
    await fireEvent.press(screen.getByTestId('block-confirm'));
    await fireEvent.press(screen.getByTestId('block-confirm'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(2));
  });

  it('stays on the screen with a localized error and can try again', async () => {
    const view = await open([blockMock({ result: failure('INTERNAL_ERROR') }), blockMock()]);
    await fireEvent.press(screen.getByTestId('block-confirm'));
    await view.release();
    expect(await screen.findByTestId('block-error')).toHaveTextContent(/Something went wrong/);
    expect(router.back).not.toHaveBeenCalled();
    await fireEvent.press(screen.getByTestId('block-confirm'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(2));
  });

  it('says the person is no longer available on NOT_FOUND, without saying why', async () => {
    const view = await open([blockMock({ result: failure('NOT_FOUND') })]);
    await fireEvent.press(screen.getByTestId('block-confirm'));
    await view.release();
    expect(await screen.findByTestId('block-gone')).toBeTruthy();
    expect(screen.getByText('This person is no longer available')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
  });
});

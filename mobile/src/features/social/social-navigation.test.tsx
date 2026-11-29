import { ApolloClient } from '@apollo/client';
import { MockLink } from '@apollo/client/testing';
import path from 'node:path';

import { fireEvent, renderRouter, screen } from 'expo-router/testing-library';

import { unreadCountMock } from '@/features/notifications/test-utils';
import { createAppCache } from '@/lib/apollo';
import { preloadRoutes } from '@/features/shell/preload-routes';
import { initI18n } from '@/lib/i18n';

import { useSessionStore } from '../auth/session-store';
import { createTestRuntime as mockCreateTestRuntime } from '../auth/test-utils';
import { CheckInDocument } from '../checkin/checkin-operations';
import { HomeFeedDocument } from '../feed/feed-operations';
import { OwnProfileDocument } from '../profile/profile-operations';
import { ownProfileData } from '../profile/test-utils';
import { CheckInLikersDocument } from './social-operations';
import {
  commentRulesMock,
  commentsMock,
  connectionFixture,
  peoplePage,
  personFixture,
  socialCheckIn,
} from './test-utils';

initI18n('en');

let mockClient: ApolloClient | undefined;
jest.mock('../auth/api-runtime', () => ({
  createAppApiRuntime: () => mockCreateTestRuntime({ client: mockClient }),
}));
jest.mock('@/ui/theme/fonts', () => ({
  useAppFonts: () => ({ ready: true, failed: false }),
}));
jest.mock('expo-splash-screen', () => ({
  preventAutoHideAsync: jest.fn(() => Promise.resolve()),
  hideAsync: jest.fn(() => Promise.resolve()),
}));

// Absolute and derived from this file (TESTING section 7): a relative './app' follows the casing
// of the shell's working directory, which would load a second copy of React on Windows.
const appRoot = path.resolve(__dirname, '../../../app');
preloadRoutes(appRoot);

afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
  mockClient = undefined;
});

/** An app whose server answers exactly these requests, any number of times. */
function serve(mocks: object[]) {
  mockClient = new ApolloClient({
    link: new MockLink(
      [...mocks, unreadCountMock()].map((mock) => ({
        ...mock,
        maxUsageCount: Number.POSITIVE_INFINITY,
      })) as never,
    ),
    cache: createAppCache(),
  });
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
}

const stranger = {
  __typename: 'User' as const,
  id: 'user-9',
  username: 'grace',
  firstName: 'Grace',
  lastName: 'Hopper',
  avatar: null,
};

const checkInQuery = (likeCount: number) => ({
  request: { query: CheckInDocument, variables: { id: 'c1' } },
  result: {
    data: {
      checkIn: socialCheckIn('c1', {
        author: stranger,
        viewerCanEdit: false,
        viewerCanDelete: false,
        likeCount,
      }),
    },
  },
});

const likersQuery = (ids: string[]) => ({
  request: { query: CheckInLikersDocument, variables: { checkInId: 'c1' } },
  result: {
    data: {
      checkInLikers: peoplePage(
        ids.map((id) => personFixture(id)),
        null,
      ),
    },
  },
});

describe('check-in detail to likers', () => {
  it('opens the likers list through the likes entry and shows who liked', async () => {
    serve([
      checkInQuery(2),
      commentsMock([]),
      commentRulesMock(),
      likersQuery(['user-2', 'user-3']),
    ]);
    await renderRouter(appRoot, { initialUrl: '/check-in/c1' });

    await fireEvent.press(await screen.findByTestId('check-in-likers'));
    expect(await screen.findByTestId('screen-likers')).toBeTruthy();
    expect(screen).toHavePathname('/check-in/c1/likers');
    expect(await screen.findByTestId('liker-user-2')).toBeTruthy();
    expect(screen.getByTestId('liker-user-3')).toBeTruthy();
  });

  it('opens a liker’s profile from the list', async () => {
    serve([checkInQuery(1), commentsMock([]), commentRulesMock(), likersQuery(['user-2'])]);
    await renderRouter(appRoot, { initialUrl: '/check-in/c1/likers' });
    await fireEvent.press(await screen.findByTestId('liker-user-2-open'));
    expect(await screen.findByTestId('screen-user')).toBeTruthy();
    expect(screen).toHavePathname('/user/user-2');
  });
});

describe('home feed navigation', () => {
  const feed = (nodes: object[]) => ({
    request: { query: HomeFeedDocument, variables: {} },
    result: { data: { homeFeed: connectionFixture(nodes as never, null) } },
  });
  const profile = (followingCount: number) => ({
    request: { query: OwnProfileDocument },
    result: { data: ownProfileData({ followingCount }) },
  });

  it('opens the check-in from the comments entry of a card, and the likers list from there', async () => {
    const node = socialCheckIn('c1', {
      author: stranger,
      viewerCanEdit: false,
      viewerCanDelete: false,
      likeCount: 4,
    });
    serve([
      feed([node]),
      profile(3),
      commentsMock([]),
      commentRulesMock(),
      likersQuery(['user-2']),
    ]);
    await renderRouter(appRoot, { initialUrl: '/' });

    await fireEvent.press(await screen.findByTestId('feed-check-in-c1-comments'));
    expect(await screen.findByTestId('screen-checkInDetail')).toBeTruthy();
    expect(screen).toHavePathname('/check-in/c1');

    await fireEvent.press(await screen.findByTestId('check-in-likers'));
    expect(await screen.findByTestId('screen-likers')).toBeTruthy();
  });

  it('opens the author’s profile from the card header', async () => {
    const node = socialCheckIn('c1', { author: stranger });
    serve([feed([node]), profile(3)]);
    await renderRouter(appRoot, { initialUrl: '/' });
    await fireEvent.press(await screen.findByTestId('feed-check-in-c1-author-link'));
    expect(await screen.findByTestId('screen-user')).toBeTruthy();
    expect(screen).toHavePathname('/user/user-9');
  });

  it('leads a viewer who follows nobody from the empty feed to people search', async () => {
    serve([feed([]), profile(0)]);
    await renderRouter(appRoot, { initialUrl: '/' });
    await fireEvent.press(await screen.findByRole('button', { name: 'Find people' }));
    expect(await screen.findByTestId('screen-search')).toBeTruthy();
    expect(screen).toHavePathname('/search');
  });
});

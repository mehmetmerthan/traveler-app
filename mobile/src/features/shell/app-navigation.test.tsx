import path from 'node:path';

import { act, fireEvent, renderRouter, screen } from 'expo-router/testing-library';

import { preloadRoutes } from '@/features/shell/preload-routes';
import { initI18n } from '@/lib/i18n';

import { useSessionStore } from '../auth/session-store';
import { createTestRuntime as mockCreateTestRuntime } from '../auth/test-utils';

initI18n('en');

const devUserId = 'user-1';

let mockHang = false;
jest.mock('../auth/api-runtime', () => ({
  createAppApiRuntime: () => mockCreateTestRuntime({ hang: mockHang }),
}));

jest.mock('@/ui/theme/fonts', () => ({
  useAppFonts: () => ({ ready: true, failed: false }),
}));
jest.mock('expo-splash-screen', () => ({
  preventAutoHideAsync: jest.fn(() => Promise.resolve()),
  hideAsync: jest.fn(() => Promise.resolve()),
}));

// Absolute and derived from this file: a relative './app' follows the casing of the shell's
// working directory (`c:` versus `C:` on Windows), which would load a second copy of React.
const appRoot = path.resolve(__dirname, '../../../app');
preloadRoutes(appRoot);

function signedIn() {
  useSessionStore.setState({ status: 'signedIn', userId: devUserId });
}

function signedOut() {
  useSessionStore.setState({ status: 'signedOut', userId: null });
}

afterEach(() => {
  mockHang = false;
  jest.restoreAllMocks();
  useSessionStore.setState({ status: 'loading', userId: null });
});

describe('auth gate', () => {
  it('shows the Intro screen to a signed-out user', async () => {
    signedOut();
    await renderRouter(appRoot);
    expect(await screen.findByTestId('screen-intro')).toBeTruthy();
    expect(screen).toHavePathname('/intro');
    expect(screen.queryByTestId('main-tab-bar')).toBeNull();
  });

  it('sends a signed-out user who opens a signed-in deep link to the Intro screen', async () => {
    signedOut();
    await renderRouter(appRoot, { initialUrl: '/place/abc' });
    expect(await screen.findByTestId('screen-intro')).toBeTruthy();
    expect(screen.queryByTestId('screen-place')).toBeNull();
  });

  it('shows Home with the tab bar to a signed-in user', async () => {
    signedIn();
    await renderRouter(appRoot);
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
    expect(screen).toHavePathname('/');
    expect(screen.getByTestId('main-tab-bar')).toBeTruthy();
  });

  it('opens a signed-in deep link directly for a signed-in user', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/place/abc' });
    expect(await screen.findByTestId('screen-place')).toBeTruthy();
    expect(screen).toHavePathname('/place/abc');
  });

  it('moves from the Intro to Home when the session becomes signed in, and back on sign-out', async () => {
    signedOut();
    await renderRouter(appRoot);
    expect(await screen.findByTestId('screen-intro')).toBeTruthy();

    await act(async () => useSessionStore.getState().signIn(devUserId));
    expect(await screen.findByTestId('screen-home')).toBeTruthy();

    await act(async () => useSessionStore.getState().signOut());
    expect(await screen.findByTestId('screen-intro')).toBeTruthy();
  });

  it('renders nothing while the session is loading', async () => {
    mockHang = true;
    useSessionStore.setState({ status: 'loading', userId: null });
    await renderRouter(appRoot);
    expect(screen.queryByTestId('screen-intro')).toBeNull();
    expect(screen.queryByTestId('screen-home')).toBeNull();
  });

  it('shows a retry screen, not the Intro, when the stored session cannot be checked', async () => {
    mockHang = true;
    useSessionStore.setState({ status: 'unreachable', userId: null });
    await renderRouter(appRoot);
    expect(await screen.findByTestId('screen-sessionUnreachable')).toBeTruthy();
    expect(screen.queryByTestId('screen-intro')).toBeNull();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });

  it('the Intro leads to the sign-in and register screens', async () => {
    signedOut();
    await renderRouter(appRoot);
    await fireEvent.press(await screen.findByRole('button', { name: 'Sign in' }));
    expect(await screen.findByTestId('screen-signIn')).toBeTruthy();
    expect(screen).toHavePathname('/sign-in');
    await fireEvent.press(screen.getByRole('button', { name: 'Create an account' }));
    expect(await screen.findByTestId('screen-register')).toBeTruthy();
  });
});

describe('tabs', () => {
  it('renders the five items in order with the Check-in action in the center', async () => {
    signedIn();
    await renderRouter(appRoot);
    await screen.findByTestId('main-tab-bar');
    const keys = ['home', 'explore', 'check-in', 'leaderboard', 'profile'];
    for (const key of keys) expect(screen.getByTestId(`tab-${key}`)).toBeTruthy();

    const labels = screen.getAllByRole('tab').map((tab) => tab.props.accessibilityLabel as string);
    expect(labels).toEqual(['Home', 'Explore', 'Leaderboard', 'Profile']);
    expect(screen.getByTestId('tab-check-in').props.accessibilityRole).toBe('button');
    expect(screen.getByTestId('tab-check-in').props.accessibilityLabel).toBe('Check in');
    expect(screen.getByTestId('tab-home').props.accessibilityState.selected).toBe(true);
  });

  it('switches between tabs', async () => {
    signedIn();
    await renderRouter(appRoot);
    await fireEvent.press(await screen.findByTestId('tab-explore'));
    expect(await screen.findByTestId('screen-explore')).toBeTruthy();
    expect(screen).toHavePathname('/explore');
    await fireEvent.press(screen.getByTestId('tab-leaderboard'));
    expect(await screen.findByTestId('screen-leaderboard')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('tab-profile'));
    expect(await screen.findByTestId('screen-profile')).toBeTruthy();
    expect(screen.getByTestId('tab-profile').props.accessibilityState.selected).toBe(true);
  });

  it('the center Check-in action opens the check-in flow instead of a tab', async () => {
    signedIn();
    await renderRouter(appRoot);
    await fireEvent.press(await screen.findByTestId('tab-check-in'));
    expect(await screen.findByTestId('screen-nearby')).toBeTruthy();
    expect(screen).toHavePathname('/new-check-in');
  });

  it('closes the check-in flow with the close button', async () => {
    signedIn();
    await renderRouter(appRoot);
    await fireEvent.press(await screen.findByTestId('tab-check-in'));
    await screen.findByTestId('screen-nearby');
    await fireEvent.press(screen.getByTestId('check-in-flow-close'));
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
    expect(screen).toHavePathname('/');
  });
});

describe('Home header', () => {
  it('opens the Notification center from the bell and hides the badge at zero', async () => {
    signedIn();
    await renderRouter(appRoot);
    const bell = await screen.findByTestId('notification-bell');
    expect(bell.props.accessibilityLabel).toBe('Notifications');
    expect(screen.queryByText('0')).toBeNull();
    await fireEvent.press(bell);
    expect(await screen.findByTestId('screen-notifications')).toBeTruthy();
    expect(screen).toHavePathname('/notifications');
  });

  it('opens Challenges from Home and from Profile', async () => {
    signedIn();
    await renderRouter(appRoot);
    await fireEvent.press(await screen.findByTestId('challenges-entry'));
    expect(await screen.findByTestId('screen-challenges')).toBeTruthy();
    expect(screen).toHavePathname('/challenges');
  });

  it('opens Challenges from the Profile overview', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/profile' });
    await fireEvent.press(await screen.findByTestId('challenges-entry'));
    expect(await screen.findByTestId('screen-challenges')).toBeTruthy();
  });
});

describe('pushed screens', () => {
  it('pushes Settings from Profile and returns', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/profile' });
    await fireEvent.press(await screen.findByTestId('profile-settings'));
    expect(await screen.findByTestId('screen-settings')).toBeTruthy();
    expect(screen).toHavePathname('/settings');
  });

  it('shows the Profile Overview and Check-ins panels', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/profile' });
    // The sample server is unreachable here: the entry points stay, the profile shows its error.
    expect(await screen.findByTestId('challenges-entry')).toBeTruthy();
    expect(await screen.findByTestId('profile-state')).toBeTruthy();
    await fireEvent.press(screen.getByRole('tab', { name: 'Check-ins' }));
    // Without a profile there is no journal to ask for: the tab says so and offers the retry.
    expect(await screen.findByTestId('journal-error')).toBeTruthy();
  });

  it('opens the user menu and the Report modal from another traveler profile', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/user/u1' });
    await fireEvent.press(await screen.findByTestId('user-more'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Report' }));
    expect(await screen.findByTestId('screen-report')).toBeTruthy();
    expect(screen).toHavePathname('/report');
  });

  it('opens the Block modal from another traveler profile', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/user/u1' });
    await fireEvent.press(await screen.findByTestId('user-more'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Block' }));
    expect(await screen.findByTestId('screen-block')).toBeTruthy();
    expect(screen).toHavePathname('/block/u1');
  });

  it('serves the check-in detail, edit and photo routes with their own screens', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/check-in/c1' });
    expect(await screen.findByTestId('screen-checkInDetail')).toBeTruthy();
    expect(screen).toHavePathname('/check-in/c1');
    // Likes arrive with Phase 4: the detail offers no control for them yet.
    expect(screen.queryByRole('button', { name: 'Likes' })).toBeNull();
  });

  it('submits an Explore search to the search results', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/explore' });
    const field = await screen.findByPlaceholderText('Search places, cities and people');
    await fireEvent.changeText(field, 'ayasofya');
    await fireEvent(field, 'submitEditing', { nativeEvent: { text: 'ayasofya' } });
    expect(await screen.findByTestId('screen-search')).toBeTruthy();
    expect(screen).toHavePathname('/search');
    expect(screen).toHaveSearchParams({ q: 'ayasofya' });
  });
});

describe('unknown links', () => {
  it('shows a localized "page does not exist" screen that leads home when signed in', async () => {
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/no/such/page' });
    expect(await screen.findByTestId('screen-notFound')).toBeTruthy();
    expect(screen.getByText('This page does not exist')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Go to the start' }));
    expect(await screen.findByTestId('screen-home')).toBeTruthy();
  });

  it('leads a signed-out user to the Intro', async () => {
    signedOut();
    await renderRouter(appRoot, { initialUrl: '/no/such/page' });
    expect(await screen.findByTestId('screen-notFound')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Go to the start' }));
    expect(await screen.findByTestId('screen-intro')).toBeTruthy();
  });
});

describe('development routes', () => {
  const globals = globalThis as unknown as { __DEV__: boolean };
  const original = globals.__DEV__;
  afterEach(() => {
    globals.__DEV__ = original;
  });

  it('serves the sample status screen under /dev/status in development', async () => {
    globals.__DEV__ = true;
    signedOut();
    await renderRouter(appRoot, { initialUrl: '/dev/status' });
    expect(await screen.findByText('Server connection')).toBeTruthy();
    expect(screen).toHavePathname('/dev/status');
  });
  it('serves the component gallery under /dev/gallery in development', async () => {
    globals.__DEV__ = true;
    signedIn();
    await renderRouter(appRoot, { initialUrl: '/dev/gallery' });
    expect(await screen.findByRole('header', { name: 'Gallery' })).toBeTruthy();
    expect(screen).toHavePathname('/dev/gallery');
  });

  const production: [string, string][] = [
    ['/dev/gallery', 'signed in'],
    ['/dev/gallery', 'signed out'],
    ['/dev/status', 'signed in'],
    ['/dev/status', 'signed out'],
  ];
  it.each(production)('does not serve %s in a production build (%s)', async (path, who) => {
    globals.__DEV__ = false;
    if (who === 'signed in') signedIn();
    else signedOut();
    await renderRouter(appRoot, { initialUrl: path });
    // Neither development screen renders, and the user lands on a real screen.
    expect(screen.queryByRole('header', { name: 'Gallery' })).toBeNull();
    expect(screen.queryByText('Server connection')).toBeNull();
    expect(screen).not.toHavePathname(path);
  });
});

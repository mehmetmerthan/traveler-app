import { ApolloClient } from '@apollo/client';
import { MockLink } from '@apollo/client/testing';
import path from 'node:path';

import { fireEvent, renderRouter, screen } from 'expo-router/testing-library';

import { createAppCache } from '@/lib/apollo';
import { unreadCountMock } from '@/features/notifications/test-utils';
import { preloadRoutes } from '@/features/shell/preload-routes';
import { initI18n } from '@/lib/i18n';
import { languages } from '@/lib/i18n/languages';
import { routes } from '@/lib/routes';

import { useSessionStore } from '../auth/session-store';
import { OwnProfileDocument } from '../profile/profile-operations';
import { ownProfileData } from '../profile/test-utils';
import { createTestRuntime as mockCreateTestRuntime } from '../auth/test-utils';

initI18n('en');

const devUserId = 'user-1';

let mockHang = false;
let mockClient: ApolloClient | undefined;
jest.mock('../auth/api-runtime', () => ({
  createAppApiRuntime: () => mockCreateTestRuntime({ hang: mockHang, client: mockClient }),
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

afterEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
  mockClient = undefined;
});

/** An app whose server always answers the own-profile query (every other request fails). */
function serveOwnProfile() {
  mockClient = new ApolloClient({
    link: new MockLink([
      {
        request: { query: OwnProfileDocument },
        result: { data: ownProfileData() },
        maxUsageCount: Number.POSITIVE_INFINITY,
      },
      unreadCountMock(),
    ]),
    cache: createAppCache(),
  });
}

/** Every screen of DESIGN_SYSTEM section 10 with the path it is served at and its test id. */
const signedOutScreens: [string, string][] = [
  ['Intro', 'screen-intro'],
  ['Sign in', 'screen-signIn'],
  ['Register', 'screen-register'],
  ['Verify email', 'screen-verifyEmail'],
  ['Forgot password', 'screen-forgotPassword'],
  ['Reset password', 'screen-resetPassword'],
];
const signedOutPaths = [
  routes.intro,
  routes.signIn,
  routes.register,
  routes.verifyEmail,
  routes.forgotPassword,
  routes.resetPassword,
];

const signedInScreens: [string, string, string][] = [
  ['Home', String(routes.home), 'screen-home'],
  ['Explore', String(routes.explore), 'screen-explore'],
  ['Leaderboard', String(routes.leaderboard), 'screen-leaderboard'],
  ['Profile', String(routes.profile), 'screen-profile'],
  ['Check-in: Nearby', String(routes.newCheckIn), 'screen-nearby'],
  ['Check-in: Compose', String(routes.compose('p1')), 'screen-compose'],
  ['Check-in: Result', String(routes.checkInResult('c1')), 'screen-result'],
  ['Check-in detail', String(routes.checkIn('c1')), 'screen-checkInDetail'],
  ['Edit check-in', String(routes.checkInEdit('c1')), 'screen-checkInEdit'],
  ['Likers', String(routes.checkInLikers('c1')), 'screen-likers'],
  ['Photo viewer', String(routes.checkInPhotos('c1')), 'screen-photoViewer'],
  ['Explore section', String(routes.exploreSection('popular')), 'screen-exploreSection'],
  ['Place', String(routes.place('p1')), 'screen-place'],
  ['City', String(routes.city('34')), 'screen-city'],
  ['Search', String(routes.search('x')), 'screen-search'],
  ['User', String(routes.user('u1')), 'screen-user'],
  ['Edit profile', String(routes.editProfile), 'screen-editProfile'],
  ['Hometown', String(routes.hometown), 'screen-hometown'],
  ['Followers', String(routes.followers('u1')), 'screen-followers'],
  ['Following', String(routes.following('u1')), 'screen-following'],
  ['Follow requests', String(routes.followRequests), 'screen-followRequests'],
  ['Visit map', String(routes.visitMap('u1')), 'screen-visitMap'],
  ['Statistics', String(routes.statistics('u1')), 'screen-statistics'],
  ['Badges', String(routes.badges), 'screen-badges'],
  ['Badge', String(routes.badge('b1')), 'screen-badge'],
  ['Challenges', String(routes.challenges), 'screen-challenges'],
  ['Notifications', String(routes.notifications), 'screen-notifications'],
  ['Settings', String(routes.settings), 'screen-settings'],
  ['Account info', String(routes.settingsAccount), 'screen-settingsAccount'],
  ['Change password', String(routes.settingsPassword), 'screen-settingsPassword'],
  ['Privacy', String(routes.settingsPrivacy), 'screen-settingsPrivacy'],
  [
    'Notification preferences',
    String(routes.settingsNotifications),
    'screen-settingsNotifications',
  ],
  ['Language', String(routes.settingsLanguage), 'screen-settingsLanguage'],
  ['Blocked users', String(routes.settingsBlocked), 'screen-settingsBlocked'],
  ['Help and support', String(routes.settingsHelp), 'screen-settingsHelp'],
  ['Send feedback', String(routes.settingsFeedback), 'screen-settingsFeedback'],
  ['Privacy policy', String(routes.settingsPrivacyPolicy), 'screen-settingsPrivacyPolicy'],
  ['Terms of use', String(routes.settingsTerms), 'screen-settingsTerms'],
  ['Delete account', String(routes.settingsDeleteAccount), 'screen-settingsDeleteAccount'],
  ['Report', String(routes.report('USER', 'u1')), 'screen-report'],
  ['Block', String(routes.block('u1')), 'screen-block'],
];

/**
 * Every control a screen shows has a role and an accessible name (QLT accessibility): a button,
 * link, tab, switch, checkbox or radio without a label would be unusable with a screen reader.
 */
function expectNamedControls() {
  const controls = screen.queryAllByRole(
    /^(button|link|tab|switch|checkbox|radio|radiogroup|menuitem|imagebutton|search)$/,
  );
  for (const control of controls) expect(control).toHaveAccessibleName();
  return controls.length;
}

describe('route map: signed-out screens', () => {
  it.each(signedOutScreens.map((entry, index) => [...entry, signedOutPaths[index]]))(
    '%s is served',
    async (_name, testId, path) => {
      useSessionStore.setState({ status: 'signedOut', userId: null });
      await renderRouter(appRoot, { initialUrl: String(path) });
      expect(await screen.findByTestId(String(testId))).toBeTruthy();
      expect(screen).toHavePathname(String(path));
      // The query really finds controls: every signed-out screen has buttons or links.
      expect(expectNamedControls()).toBeGreaterThan(0);
    },
  );
});

/**
 * The fewest named controls each route shows in its first rendered state (served with no data,
 * so a skeleton or a retry panel). Every route has at least one; the larger screens must keep
 * their entries and actions. Raise a number when a screen gains controls.
 */
const minimumControls: Record<string, number> = {
  '/': 5,
  '/explore': 5,
  '/leaderboard': 5,
  '/profile': 5,
  '/settings': 11,
  '/report': 5,
  '/block/u1': 3,
};

describe('route map: signed-in screens (deep links)', () => {
  it.each(signedInScreens)('%s is served at its deep-link path', async (_name, url, testId) => {
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: url });
    expect(await screen.findByTestId(testId)).toBeTruthy();
    expect(screen).toHavePathname(url.split('?')[0]);
    const path = url.split('?')[0];
    // Never vacuous: a route that rendered no control at all would pass an empty loop.
    expect(expectNamedControls()).toBeGreaterThanOrEqual(minimumControls[path] ?? 1);
  });
});

describe('settings home', () => {
  const entries: [string, string, string][] = [
    ['account', '/settings/account', 'screen-settingsAccount'],
    ['password', '/settings/password', 'screen-settingsPassword'],
    ['privacy', '/settings/privacy', 'screen-settingsPrivacy'],
    ['notifications', '/settings/notifications', 'screen-settingsNotifications'],
    ['blocked', '/settings/blocked-users', 'screen-settingsBlocked'],
    ['language', '/settings/language', 'screen-settingsLanguage'],
    ['help', '/settings/help', 'screen-settingsHelp'],
    ['feedback', '/settings/feedback', 'screen-settingsFeedback'],
    ['privacy-policy', '/settings/privacy-policy', 'screen-settingsPrivacyPolicy'],
    ['terms', '/settings/terms', 'screen-settingsTerms'],
    ['delete-account', '/settings/delete-account', 'screen-settingsDeleteAccount'],
  ];

  it.each(entries)('the %s entry opens its screen', async (entry, path, testId) => {
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: '/settings' });
    await fireEvent.press(await screen.findByTestId(`settings-entry-${entry}`));
    expect(await screen.findByTestId(testId)).toBeTruthy();
    expect(screen).toHavePathname(path);
  });

  it('signing out from Settings returns to the Intro', async () => {
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: '/settings' });
    await fireEvent.press(await screen.findByTestId('settings-sign-out'));
    expect(await screen.findByTestId('screen-intro')).toBeTruthy();
  });
});

describe('profile entries', () => {
  const entries: [string, string, string][] = [
    ['badges-action', '/badges', 'screen-badges'],
    ['map-action', `/user/${devUserId}/map`, 'screen-visitMap'],
    ['stats-action', `/user/${devUserId}/statistics`, 'screen-statistics'],
    ['hometown-action', '/profile/hometown', 'screen-hometown'],
    ['followers', `/user/${devUserId}/followers`, 'screen-followers'],
    ['following', `/user/${devUserId}/following`, 'screen-following'],
    ['requests', '/follow-requests', 'screen-followRequests'],
  ];

  it.each(entries)('the %s entry opens its screen', async (entry, path, testId) => {
    serveOwnProfile();
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: '/profile' });
    await fireEvent.press(await screen.findByTestId(`profile-entry-${entry}`));
    expect(await screen.findByTestId(testId)).toBeTruthy();
    expect(screen).toHavePathname(path);
  });

  it('the Edit profile button opens Edit profile', async () => {
    serveOwnProfile();
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: '/profile' });
    await fireEvent.press(await screen.findByTestId('profile-edit'));
    expect(await screen.findByTestId('screen-editProfile')).toBeTruthy();
    expect(screen).toHavePathname('/profile/edit');
  });

  it('Edit profile leads to the Hometown picker', async () => {
    serveOwnProfile();
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: '/profile/edit' });
    await fireEvent.press(await screen.findByTestId('edit-hometown'));
    expect(await screen.findByTestId('screen-hometown')).toBeTruthy();
  });
});

describe('challenges panels', () => {
  it('switches between Active, Completed and Past', async () => {
    useSessionStore.setState({ status: 'signedIn', userId: devUserId });
    await renderRouter(appRoot, { initialUrl: '/challenges' });
    expect(await screen.findByTestId('challenges-list-active')).toBeTruthy();
    await fireEvent.press(screen.getByRole('tab', { name: 'Completed' }));
    expect(await screen.findByTestId('challenges-list-completed')).toBeTruthy();
    await fireEvent.press(screen.getByRole('tab', { name: 'Past' }));
    expect(await screen.findByTestId('challenges-list-past')).toBeTruthy();
  });
});

describe('screen copy', () => {
  it('holds a header title in Turkish and English for every screen, and no placeholder bodies', () => {
    for (const language of ['tr', 'en'] as const) {
      const catalog = languages[language].translation.screens as Record<
        string,
        { title?: string; body?: string }
      >;
      for (const entry of Object.values(catalog)) {
        expect(entry.title?.length ?? 0).toBeGreaterThan(0);
        // "Coming soon" style copy belongs to screens that no longer exist.
        expect(Object.keys(entry)).toEqual(['title']);
      }
    }
  });
});

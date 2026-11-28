import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { router } from 'expo-router';

import { routes } from '@/lib/routes';

import { OwnProfileDocument } from './profile-operations';
import { ProfileScreen } from './profile-screen';
import { ownProfileData, photo, province, renderWithApi } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

beforeEach(() => {
  jest.clearAllMocks();
});

/** expo-image hands its source on as a list. */
function sourceOf(testID: string) {
  return [screen.getByTestId(testID).props.source].flat()[0];
}

const success = (overrides = {}) => ({
  request: { query: OwnProfileDocument },
  result: { data: ownProfileData(overrides) },
});

describe('own profile', () => {
  it('shows the skeleton while loading, then the header with every PRF-1 field', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success({
          hometown: province('06', 'Ankara'),
          avatar: photo('a1'),
          cover: photo('c1'),
          socialLinks: [
            { __typename: 'SocialLink', platform: 'INSTAGRAM', url: 'https://instagram.com/ada' },
          ],
        }),
      ],
    });
    expect(screen.getByTestId('profile-skeleton')).toBeTruthy();
    expect(screen.queryByTestId('profile-name')).toBeNull();

    await release();

    expect(await screen.findByTestId('profile-name')).toHaveTextContent('Ada Lovelace');
    expect(screen.queryByTestId('profile-skeleton')).toBeNull();
    expect(screen.getByTestId('profile-username')).toHaveTextContent('@ada');
    expect(screen.getByTestId('profile-bio')).toHaveTextContent('Collecting cities.');
    expect(screen.getByTestId('profile-hometown')).toHaveTextContent(/Hometown: Ankara/);
    expect(screen.getByLabelText('Followers: 12')).toBeTruthy();
    expect(screen.getByLabelText('Following: 7')).toBeTruthy();
    expect(screen.getByLabelText('Places visited: 41')).toBeTruthy();
    expect(screen.getByLabelText('Points: 1,280')).toBeTruthy();
    expect(screen.getByTestId('profile-link-INSTAGRAM')).toBeTruthy();
    // The photo URLs are used exactly as the server returned them.
    expect(sourceOf('profile-avatar-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/a1' }),
    );
    expect(sourceOf('profile-cover-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/c1' }),
    );
  });

  it('sends the access token with requests to the API only', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        success({
          avatar: { ...photo('a1'), url: '/api/media/files/key-1' },
          cover: photo('c1'),
        }),
      ],
    });
    await release();
    await waitFor(() =>
      expect(sourceOf('profile-avatar-image')).toEqual({
        uri: 'https://api.example.com/api/media/files/key-1',
        headers: { Authorization: 'Bearer token-1' },
      }),
    );
    // Another host never receives the token.
    expect(sourceOf('profile-cover-image')).toEqual({
      uri: 'https://media.example.com/files/c1',
    });
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        { request: { query: OwnProfileDocument }, error: new TypeError('Network request failed') },
        success(),
      ],
    });
    await release();

    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await release();

    expect(await screen.findByTestId('profile-name')).toBeTruthy();
    expect(screen.queryByText('You are offline')).toBeNull();
  });

  it('shows the offline state when the device is offline and nothing is loaded', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [
        { request: { query: OwnProfileDocument }, error: new TypeError('Network request failed') },
      ],
      offline: true,
    });
    await release();
    expect(
      await screen.findByText('Connect to the internet to load this, then try again.'),
    ).toBeTruthy();
  });

  it('opens Edit profile and Settings', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await release();
    await fireEvent.press(await screen.findByTestId('profile-edit'));
    expect(router.push).toHaveBeenCalledWith(routes.editProfile);
    await fireEvent.press(screen.getByTestId('profile-settings'));
    expect(router.push).toHaveBeenCalledWith(routes.settings);
  });

  it('keeps the Challenges entry reachable while the profile is loading', async () => {
    await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await fireEvent.press(screen.getByTestId('challenges-entry'));
    expect(router.push).toHaveBeenCalledWith(routes.challenges);
  });
});

describe('own profile tabs', () => {
  it('shows designed empty states for the sections that arrive later', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await release();
    await screen.findByTestId('profile-name');

    expect(screen.getByTestId('profile-badges-empty')).toBeTruthy();
    expect(screen.getByTestId('profile-progress-empty')).toBeTruthy();
    expect(screen.getByTestId('profile-map-empty')).toBeTruthy();
    expect(screen.getByTestId('profile-achievements-empty')).toBeTruthy();
    // Counts the server already sends are real.
    expect(screen.getByLabelText('Check-ins: 58')).toBeTruthy();
  });

  it('opens badges, the visit map and statistics from their sections', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await release();
    await screen.findByTestId('profile-name');

    await fireEvent.press(screen.getByTestId('profile-entry-badges-action'));
    expect(router.push).toHaveBeenCalledWith(routes.badges);
    await fireEvent.press(screen.getByTestId('profile-entry-map-action'));
    expect(router.push).toHaveBeenCalledWith(routes.visitMap('user-1'));
    await fireEvent.press(screen.getByTestId('profile-entry-stats-action'));
    expect(router.push).toHaveBeenCalledWith(routes.statistics('user-1'));
    await fireEvent.press(screen.getByTestId('profile-entry-followers'));
    expect(router.push).toHaveBeenCalledWith(routes.followers('user-1'));
  });

  it('switches to Check-ins: an empty journal with a way forward', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, {
      mocks: [success({ checkInsCount: 0 })],
    });
    await release();
    await screen.findByTestId('profile-name');

    await fireEvent.press(screen.getByRole('tab', { name: 'Check-ins' }));
    expect(await screen.findByText('No check-ins yet')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Discover places' }));
    expect(router.push).toHaveBeenCalledWith(routes.explore);
  });

  it('says honestly that the journal list is not available yet when check-ins exist', async () => {
    const { release } = await renderWithApi(<ProfileScreen />, { mocks: [success()] });
    await release();
    await screen.findByTestId('profile-name');

    await fireEvent.press(screen.getByRole('tab', { name: 'Check-ins' }));
    expect(await screen.findByText('58 check-ins')).toBeTruthy();
  });
});

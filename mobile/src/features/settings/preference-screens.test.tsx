import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { GraphQLError } from 'graphql';

import {
  OwnProfileDocument,
  SetLanguageDocument,
  SetProfilePrivacyDocument,
} from '@/features/profile/profile-operations';
import { ownProfileData, profilePayload, renderWithApi } from '@/features/profile/test-utils';
import { i18n } from '@/lib/i18n';
import { loadLanguagePreference } from '@/lib/i18n/language-preference';

import {
  LanguageScreen,
  NotificationPreferencesScreen,
  PrivacySettingsScreen,
} from './preference-screens';
import {
  NotificationPreferencesDocument,
  StaticPageDocument,
  UpdateNotificationPreferenceDocument,
} from './settings-operations';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

beforeEach(async () => {
  jest.clearAllMocks();
  await i18n.changeLanguage('en');
});

afterAll(async () => {
  await i18n.changeLanguage('en');
});

const types = [
  'NEW_FOLLOWER',
  'FOLLOW_REQUEST',
  'FOLLOW_REQUEST_ACCEPTED',
  'CHECKIN_LIKED',
  'CHECKIN_COMMENTED',
  'BADGE_EARNED',
  'CHALLENGE_COMPLETED',
  'MONTHLY_CHAMPION',
] as const;

const preferences = (off: readonly string[] = []) =>
  types.map((type) => ({
    __typename: 'NotificationPreference' as const,
    type,
    pushEnabled: !off.includes(type),
  }));

const loadPreferences = (off: readonly string[] = []) => ({
  request: { query: NotificationPreferencesDocument },
  result: { data: { notificationPreferences: preferences(off) } },
});

const toggleMock = (type: string, pushEnabled: boolean, result: object) => ({
  request: {
    query: UpdateNotificationPreferenceDocument,
    variables: { input: { type, pushEnabled } },
  },
  ...result,
});

const switchValue = (type: string) =>
  screen.getByTestId(`notification-switch-${type}`).props.value as boolean;

describe('notification preferences', () => {
  it('shows the skeleton, then one localized switch for each of the eight types', async () => {
    const view = await renderWithApi(<NotificationPreferencesScreen />, {
      mocks: [loadPreferences(['CHECKIN_LIKED'])],
    });
    expect(screen.getByTestId('notifications-skeleton')).toBeTruthy();
    expect(screen.getByTestId('screen-settingsNotifications')).toBeTruthy();
    await view.release();

    expect(await screen.findByText('New followers')).toBeTruthy();
    for (const type of types) {
      expect(screen.getByTestId(`notification-switch-${type}`)).toBeTruthy();
    }
    expect(screen.getByText('Likes')).toBeTruthy();
    expect(screen.getByText('Monthly champion')).toBeTruthy();
    expect(switchValue('CHECKIN_LIKED')).toBe(false);
    expect(switchValue('NEW_FOLLOWER')).toBe(true);
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<NotificationPreferencesScreen />, {
      mocks: [
        {
          request: { query: NotificationPreferencesDocument },
          error: new TypeError('Network request failed'),
        },
        loadPreferences(),
      ],
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('New followers')).toBeTruthy();
  });

  it('flips a switch at once and keeps it when the server confirms', async () => {
    const view = await renderWithApi(<NotificationPreferencesScreen />, {
      mocks: [
        loadPreferences(),
        toggleMock('CHECKIN_LIKED', false, {
          result: {
            data: {
              updateNotificationPreference: {
                __typename: 'NotificationPreferencesPayload',
                preferences: preferences(['CHECKIN_LIKED']),
              },
            },
          },
        }),
      ],
    });
    await view.release();
    await screen.findByText('Likes');

    await fireEvent(screen.getByTestId('notification-switch-CHECKIN_LIKED'), 'valueChange', false);
    // The request is held: the switch already shows the new value.
    expect(switchValue('CHECKIN_LIKED')).toBe(false);
    await view.release();
    await waitFor(() => expect(switchValue('CHECKIN_LIKED')).toBe(false));
    expect(switchValue('NEW_FOLLOWER')).toBe(true);
  });

  it('rolls the switch back and says so when the server refuses', async () => {
    const view = await renderWithApi(<NotificationPreferencesScreen />, {
      mocks: [
        loadPreferences(),
        toggleMock('BADGE_EARNED', false, {
          result: { errors: [new GraphQLError('x', { extensions: { code: 'INTERNAL_ERROR' } })] },
        }),
      ],
    });
    await view.release();
    await screen.findByText('Badges');

    await fireEvent(screen.getByTestId('notification-switch-BADGE_EARNED'), 'valueChange', false);
    expect(switchValue('BADGE_EARNED')).toBe(false);
    await view.release();

    await waitFor(() => expect(switchValue('BADGE_EARNED')).toBe(true));
    expect(
      await screen.findByText('Something went wrong on our side. Please try again in a moment.'),
    ).toBeTruthy();
  });
});

describe('privacy', () => {
  const load = (isPrivate: boolean) => ({
    request: { query: OwnProfileDocument },
    result: { data: ownProfileData({ isPrivate }) },
  });
  const setPrivacy = (isPrivate: boolean, result: object) => ({
    request: { query: SetProfilePrivacyDocument, variables: { input: { isPrivate } } },
    ...result,
  });

  it('shows the skeleton, then the toggle with its plain-words explanation', async () => {
    const view = await renderWithApi(<PrivacySettingsScreen />, { mocks: [load(false)] });
    expect(screen.getByTestId('privacy-skeleton')).toBeTruthy();
    await view.release();
    expect(await screen.findByTestId('privacy-switch')).toBeTruthy();
    expect(screen.getByTestId('privacy-switch').props.value).toBe(false);
    expect(screen.getByText('What a public account means')).toBeTruthy();
    expect(screen.getByText('Anyone can follow you without asking.')).toBeTruthy();
  });

  it('makes the account private straight away', async () => {
    const view = await renderWithApi(<PrivacySettingsScreen />, {
      mocks: [
        load(false),
        setPrivacy(true, {
          result: { data: { setProfilePrivacy: profilePayload({ isPrivate: true }) } },
        }),
      ],
    });
    await view.release();
    await screen.findByTestId('privacy-switch');
    await fireEvent(screen.getByTestId('privacy-switch'), 'valueChange', true);
    // Held: the switch shows the new state and cannot be flipped again.
    expect(screen.getByTestId('privacy-switch').props.value).toBe(true);
    expect(screen.getByTestId('privacy-switch').props.disabled).toBe(true);
    await view.release();

    expect(await screen.findByText('Your account is now private')).toBeTruthy();
    expect(screen.getByText('What a private account means')).toBeTruthy();
    expect(screen.getByTestId('privacy-switch').props.value).toBe(true);
  });

  it('asks before making a private account public', async () => {
    const view = await renderWithApi(<PrivacySettingsScreen />, {
      mocks: [
        load(true),
        setPrivacy(false, {
          result: { data: { setProfilePrivacy: profilePayload({ isPrivate: false }) } },
        }),
      ],
    });
    await view.release();
    await screen.findByTestId('privacy-switch');

    await fireEvent(screen.getByTestId('privacy-switch'), 'valueChange', false);
    expect(await screen.findByText('Make your account public?')).toBeTruthy();
    // The confirmation says what happens to waiting requests (BR-12.6), and so does the screen.
    expect(screen.getByText(/Follow requests that are waiting will be accepted/)).toBeTruthy();
    expect(screen.getByTestId('privacy-consequences')).toHaveTextContent(
      /follow requests that are waiting are accepted automatically/,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.getByTestId('privacy-switch').props.value).toBe(true);

    await fireEvent(screen.getByTestId('privacy-switch'), 'valueChange', false);
    await fireEvent.press(await screen.findByRole('button', { name: 'Make public' }));
    await view.release();
    expect(await screen.findByText('Your account is now public')).toBeTruthy();
    expect(screen.getByTestId('privacy-switch').props.value).toBe(false);
  });

  it('restores the switch when saving fails', async () => {
    const view = await renderWithApi(<PrivacySettingsScreen />, {
      mocks: [
        load(false),
        setPrivacy(true, {
          result: { errors: [new GraphQLError('x', { extensions: { code: 'INTERNAL_ERROR' } })] },
        }),
      ],
    });
    await view.release();
    await screen.findByTestId('privacy-switch');
    await fireEvent(screen.getByTestId('privacy-switch'), 'valueChange', true);
    await view.release();
    await waitFor(() => expect(screen.getByTestId('privacy-switch').props.value).toBe(false));
    expect(
      await screen.findByText('Something went wrong on our side. Please try again in a moment.'),
    ).toBeTruthy();
  });
});

describe('language', () => {
  const setLanguage = (language: 'TR' | 'EN') => ({
    request: { query: SetLanguageDocument, variables: { input: { language } } },
    result: {
      data: {
        setLanguage: profilePayload({}, { language }),
      },
    },
  });

  it('switches to Turkish and back at once, re-rendering the screen', async () => {
    const view = await renderWithApi(<LanguageScreen />, {
      mocks: [setLanguage('TR'), setLanguage('EN')],
    });
    expect(
      screen.getByText(
        'The app switches right away. Your choice is saved on this device and on your account.',
      ),
    ).toBeTruthy();
    expect(screen.getByTestId('language-en')).toBeSelected();

    await fireEvent.press(screen.getByTestId('language-tr'));
    // The switch does not wait for the server.
    expect(
      await screen.findByText(
        'Uygulama hemen yeni dile geçer. Seçimin bu cihazda ve hesabında saklanır.',
      ),
    ).toBeTruthy();
    expect(i18n.language).toBe('tr');
    expect(screen.getByTestId('language-tr')).toBeSelected();
    await view.release();
    await waitFor(async () => expect(await loadLanguagePreference()).toBe('tr'));

    await fireEvent.press(screen.getByTestId('language-en'));
    expect(
      await screen.findByText(
        'The app switches right away. Your choice is saved on this device and on your account.',
      ),
    ).toBeTruthy();
    await view.release();
    await waitFor(async () => expect(await loadLanguagePreference()).toBe('en'));
  });

  it('keeps the choice on the device and says so when the account cannot be updated', async () => {
    const view = await renderWithApi(<LanguageScreen />, {
      mocks: [
        {
          request: { query: SetLanguageDocument, variables: { input: { language: 'TR' } } },
          error: new TypeError('Network request failed'),
        },
      ],
    });
    await fireEvent.press(screen.getByTestId('language-tr'));
    await view.release();
    expect(
      await screen.findByText('Dilin bu cihazda kaydedildi ama hesabın güncellenemedi.'),
    ).toBeTruthy();
    expect(i18n.language).toBe('tr');
  });

  it('drops cached server text written in the old language', async () => {
    const view = await renderWithApi(<LanguageScreen />, { mocks: [setLanguage('TR')] });
    const page = {
      __typename: 'StaticPage' as const,
      slug: 'HELP' as const,
      title: 'Help',
      body: 'Body',
      updatedAt: '2026-03-01T09:00:00Z',
    };
    view.client.writeQuery({
      query: StaticPageDocument,
      variables: { slug: 'HELP' },
      data: { staticPage: page },
    });
    await fireEvent.press(screen.getByTestId('language-tr'));
    await view.release();
    await waitFor(() =>
      expect(
        view.client.readQuery({ query: StaticPageDocument, variables: { slug: 'HELP' } }),
      ).toBeNull(),
    );
  });
});

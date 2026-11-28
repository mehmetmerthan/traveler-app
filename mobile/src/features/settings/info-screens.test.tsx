import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { GraphQLError } from 'graphql';
import { router } from 'expo-router';

import { renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import {
  appVersion,
  BlockedUsersScreen,
  FeedbackScreen,
  HelpScreen,
  PrivacyPolicyScreen,
  TermsScreen,
} from './info-screens';
import { SendFeedbackDocument, StaticPageDocument } from './settings-operations';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

jest.mock('expo-constants', () => ({
  __esModule: true,
  default: { expoConfig: { version: '1.4.2' } },
}));

beforeEach(() => {
  jest.clearAllMocks();
});

const page = (slug: 'HELP' | 'PRIVACY_POLICY' | 'TERMS_OF_USE', title: string, body: string) => ({
  request: { query: StaticPageDocument, variables: { slug } },
  result: {
    data: {
      staticPage: {
        __typename: 'StaticPage',
        slug,
        title,
        body,
        updatedAt: '2026-03-01T09:00:00Z',
      },
    },
  },
});

describe('blocked users', () => {
  it('says truthfully that nobody is blocked yet', async () => {
    await renderWithApi(<BlockedUsersScreen />, { mocks: [] });
    expect(screen.getByTestId('screen-settingsBlocked')).toBeTruthy();
    expect(screen.getByText('No blocked users')).toBeTruthy();
  });
});

describe('static pages', () => {
  const body =
    '# Getting started\n\nCheck in at places you visit.\n\n# Your points\n\nPoints come from the server.\nThey are never calculated here.';

  it('shows the skeleton, then headings and paragraphs from the plain-text body', async () => {
    const view = await renderWithApi(<HelpScreen />, {
      mocks: [page('HELP', 'Help and support', body)],
    });
    expect(screen.getByTestId('static-page-skeleton')).toBeTruthy();
    expect(screen.getByTestId('screen-settingsHelp')).toBeTruthy();
    await view.release();

    const first = await screen.findByText('Getting started');
    expect(first.props.accessibilityRole).toBe('header');
    expect(screen.getByText('Your points').props.accessibilityRole).toBe('header');
    expect(screen.getByText('Check in at places you visit.')).toBeTruthy();
    // Line breaks inside a paragraph are kept.
    expect(
      screen.getByText('Points come from the server.\nThey are never calculated here.'),
    ).toBeTruthy();
    // No markup characters leak into the text.
    expect(screen.queryByText(/^# /)).toBeNull();
    expect(screen.getByTestId('static-page-updated')).toHaveTextContent(
      'Last updated March 1, 2026',
    );
    expect(screen.queryByTestId('static-page-skeleton')).toBeNull();
  });

  it('renders the privacy policy from its own slug', async () => {
    const view = await renderWithApi(<PrivacyPolicyScreen />, {
      mocks: [page('PRIVACY_POLICY', 'Privacy policy', '# What we keep\n\nOnly what you share.')],
    });
    await view.release();
    expect(await screen.findByText('What we keep')).toBeTruthy();
    expect(screen.getByText('Only what you share.')).toBeTruthy();
  });

  it('renders the terms of use from their own slug', async () => {
    const view = await renderWithApi(<TermsScreen />, {
      mocks: [page('TERMS_OF_USE', 'Terms of use', 'Be kind.')],
    });
    await view.release();
    expect(await screen.findByText('Be kind.')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<HelpScreen />, {
      mocks: [
        {
          request: { query: StaticPageDocument, variables: { slug: 'HELP' } },
          error: new TypeError('Network request failed'),
        },
        page('HELP', 'Help and support', 'Some help.'),
      ],
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Some help.')).toBeTruthy();
  });

  it('leads from Help to the feedback form', async () => {
    const view = await renderWithApi(<HelpScreen />, {
      mocks: [page('HELP', 'Help and support', 'Some help.')],
    });
    await view.release();
    await fireEvent.press(await screen.findByTestId('help-feedback'));
    expect(router.push).toHaveBeenCalledWith(routes.settingsFeedback);
  });
});

describe('send feedback', () => {
  const send = (text: string, result: object) => ({
    request: {
      query: SendFeedbackDocument,
      variables: { input: { text, appVersion: '1.4.2' } },
    },
    ...result,
  });
  const success = {
    result: { data: { sendFeedback: { __typename: 'SuccessPayload', success: true } } },
  };

  it('shows the app version and keeps Send disabled until there is text', async () => {
    await renderWithApi(<FeedbackScreen />, { mocks: [] });
    expect(screen.getByText('App version 1.4.2 is sent with your message.')).toBeTruthy();
    expect(screen.getByTestId('feedback-send')).toBeDisabled();
    await fireEvent.changeText(screen.getByLabelText('Your feedback'), '   ');
    expect(screen.getByTestId('feedback-send')).toBeDisabled();
    await fireEvent.changeText(screen.getByLabelText('Your feedback'), 'Hi');
    expect(screen.getByTestId('feedback-send')).toBeEnabled();
    expect(appVersion()).toBe('1.4.2');
  });

  it('sends the trimmed text with the version and thanks the user', async () => {
    const view = await renderWithApi(<FeedbackScreen />, {
      mocks: [send('Great app', success)],
    });
    await fireEvent.changeText(screen.getByLabelText('Your feedback'), '  Great app  ');
    await fireEvent.press(screen.getByTestId('feedback-send'));
    await waitFor(() => expect(screen.getByTestId('feedback-send')).toBeBusy());
    await view.release();

    expect(await screen.findByTestId('feedback-sent')).toBeTruthy();
    expect(screen.getByText('Thank you')).toBeTruthy();
    // Another message can be sent, starting from an empty box.
    await fireEvent.press(screen.getByRole('button', { name: 'Send more feedback' }));
    expect(screen.getByLabelText('Your feedback').props.value).toBe('');
  });

  it('keeps the draft and shows the wait when rate limited', async () => {
    const view = await renderWithApi(<FeedbackScreen />, {
      mocks: [
        send('Too soon', {
          result: {
            errors: [
              new GraphQLError('slow', {
                extensions: { code: 'RATE_LIMITED', retryAfterSeconds: 45 },
              }),
            ],
          },
        }),
        send('Too soon', success),
      ],
    });
    await fireEvent.changeText(screen.getByLabelText('Your feedback'), 'Too soon');
    await fireEvent.press(screen.getByTestId('feedback-send'));
    await view.release();

    expect(
      await screen.findByText('You are doing that too often. Try again in 45 seconds.'),
    ).toBeTruthy();
    expect(screen.getByLabelText('Your feedback').props.value).toBe('Too soon');

    // Sending again later works with the same draft.
    await fireEvent.press(screen.getByTestId('feedback-send'));
    await view.release();
    expect(await screen.findByTestId('feedback-sent')).toBeTruthy();
  });
});

import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { GraphQLError } from 'graphql';
import { router } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { ChangePasswordDocument, DeleteAccountDocument } from '@/features/auth/auth-operations';
import { OwnProfileDocument } from '@/features/profile/profile-operations';
import { ownProfileData, renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { AccountInfoScreen, ChangePasswordScreen, DeleteAccountScreen } from './account-screens';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

beforeEach(() => {
  jest.clearAllMocks();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});

const load = {
  request: { query: OwnProfileDocument },
  result: { data: ownProfileData() },
};

describe('account info', () => {
  it('shows the skeleton, then the read-only account details', async () => {
    const view = await renderWithApi(<AccountInfoScreen />, { mocks: [load] });
    expect(screen.getByTestId('account-skeleton')).toBeTruthy();
    expect(screen.getByTestId('screen-settingsAccount')).toBeTruthy();
    await view.release();

    expect(await screen.findByText('ada@example.com')).toBeTruthy();
    expect(screen.getByText('Ada Lovelace')).toBeTruthy();
    expect(screen.getByText('ada')).toBeTruthy();
    expect(screen.getByText('Verified')).toBeTruthy();
    expect(screen.getByText('January 15, 2026')).toBeTruthy();
    expect(screen.queryByTestId('account-skeleton')).toBeNull();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<AccountInfoScreen />, {
      mocks: [
        { request: { query: OwnProfileDocument }, error: new TypeError('Network request failed') },
        load,
      ],
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('ada@example.com')).toBeTruthy();
  });

  it('links the editable fields to Edit profile', async () => {
    const view = await renderWithApi(<AccountInfoScreen />, { mocks: [load] });
    await view.release();
    await fireEvent.press(await screen.findByTestId('account-edit-profile'));
    expect(router.push).toHaveBeenCalledWith(routes.editProfile);
  });
});

const changePassword = (variables: object, result: object) => ({
  request: { query: ChangePasswordDocument, variables: { input: variables } },
  ...result,
});

async function fillPasswords(current: string, next: string, confirmation = next) {
  await fireEvent.changeText(screen.getByLabelText('Current password'), current);
  await fireEvent.changeText(screen.getByLabelText('New password'), next);
  await fireEvent.changeText(screen.getByLabelText('Confirm new password'), confirmation);
}

describe('change password', () => {
  it('validates the new password and the confirmation before sending', async () => {
    await renderWithApi(<ChangePasswordScreen />, { mocks: [] });
    await fillPasswords('old-pass-1', 'short', 'different');
    await fireEvent.press(screen.getByTestId('password-submit'));
    expect(await screen.findByText('Use 8 to 128 characters.')).toBeTruthy();
    expect(screen.getByText('The passwords do not match.')).toBeTruthy();

    await fillPasswords('old-pass-1', 'longenough', 'longenough');
    await fireEvent.press(screen.getByTestId('password-submit'));
    expect(await screen.findByText('Include at least one digit.')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
  });

  it('changes the password and confirms with a toast', async () => {
    const view = await renderWithApi(<ChangePasswordScreen />, {
      mocks: [
        changePassword(
          { currentPassword: 'old-pass-1', newPassword: 'new-pass-22' },
          { result: { data: { changePassword: { __typename: 'SuccessPayload', success: true } } } },
        ),
      ],
    });
    await fillPasswords('old-pass-1', 'new-pass-22');
    await fireEvent.press(screen.getByTestId('password-submit'));
    await waitFor(() => expect(screen.getByTestId('password-submit')).toBeBusy());
    await view.release();

    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Password changed')).toBeTruthy();
  });

  it('puts a wrong current password on its field', async () => {
    const view = await renderWithApi(<ChangePasswordScreen />, {
      mocks: [
        changePassword(
          { currentPassword: 'wrong-pass-1', newPassword: 'new-pass-22' },
          {
            result: {
              errors: [new GraphQLError('bad', { extensions: { code: 'INVALID_CREDENTIALS' } })],
            },
          },
        ),
      ],
    });
    await fillPasswords('wrong-pass-1', 'new-pass-22');
    await fireEvent.press(screen.getByTestId('password-submit'));
    await view.release();

    expect(await screen.findByText('That is not your current password.')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
    expect(screen.getByLabelText('New password')).toBeTruthy();
  });

  it('shows other failures in a banner and keeps the form', async () => {
    const view = await renderWithApi(<ChangePasswordScreen />, {
      mocks: [
        changePassword(
          { currentPassword: 'old-pass-1', newPassword: 'new-pass-22' },
          {
            result: {
              errors: [new GraphQLError('x', { extensions: { code: 'INTERNAL_ERROR' } })],
            },
          },
        ),
      ],
    });
    await fillPasswords('old-pass-1', 'new-pass-22');
    await fireEvent.press(screen.getByTestId('password-submit'));
    await view.release();
    expect(await screen.findByTestId('form-error')).toBeTruthy();
  });
});

describe('delete account', () => {
  const deleteMock = (password: string, result: object) => ({
    request: { query: DeleteAccountDocument, variables: { input: { password } } },
    ...result,
  });

  it('asks for confirmation first, and cancelling deletes nothing', async () => {
    await renderWithApi(<DeleteAccountScreen />, { mocks: [] });
    expect(screen.queryByTestId('delete-password-step')).toBeNull();

    await fireEvent.press(screen.getByTestId('delete-start'));
    expect(await screen.findByText('Delete your account?')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Cancel' }));

    expect(screen.queryByText('Delete your account?')).toBeNull();
    expect(screen.queryByTestId('delete-password-step')).toBeNull();
    expect(useSessionStore.getState().status).toBe('signedIn');
  });

  it('requires the password after the confirmation', async () => {
    await renderWithApi(<DeleteAccountScreen />, { mocks: [] });
    await fireEvent.press(screen.getByTestId('delete-start'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Continue' }));
    expect(await screen.findByTestId('delete-password-step')).toBeTruthy();

    // An empty password is refused on the field and nothing is sent.
    await fireEvent.press(screen.getByTestId('delete-final'));
    expect(await screen.findByText('This field is required.')).toBeTruthy();
    expect(useSessionStore.getState().status).toBe('signedIn');
  });

  it('shows a wrong password on the field and keeps the session', async () => {
    const view = await renderWithApi(<DeleteAccountScreen />, {
      mocks: [
        deleteMock('nope-1234', {
          result: {
            errors: [new GraphQLError('bad', { extensions: { code: 'INVALID_CREDENTIALS' } })],
          },
        }),
      ],
      tokens: { accessToken: 'a', refreshToken: 'r' },
    });
    await fireEvent.press(screen.getByTestId('delete-start'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Continue' }));
    await fireEvent.changeText(screen.getByTestId('delete-password'), 'nope-1234');
    await fireEvent.press(screen.getByTestId('delete-final'));
    await view.release();

    expect(await screen.findByText('That password is not correct.')).toBeTruthy();
    expect(useSessionStore.getState().status).toBe('signedIn');
    expect(await view.tokenStore.getRefreshToken()).toBe('r');
  });

  it('deletes the account with the password, then signs out locally', async () => {
    const view = await renderWithApi(<DeleteAccountScreen />, {
      mocks: [
        deleteMock('right-pass-1', {
          result: { data: { deleteAccount: { __typename: 'SuccessPayload', success: true } } },
        }),
      ],
      tokens: { accessToken: 'a', refreshToken: 'r' },
    });
    await fireEvent.press(screen.getByTestId('delete-start'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Continue' }));
    await fireEvent.changeText(screen.getByTestId('delete-password'), 'right-pass-1');
    await fireEvent.press(screen.getByTestId('delete-final'));
    await waitFor(() => expect(screen.getByTestId('delete-final')).toBeBusy());
    // Nothing is cleared before the server confirmed.
    expect(useSessionStore.getState().status).toBe('signedIn');
    await view.release();

    await waitFor(() => expect(useSessionStore.getState().status).toBe('signedOut'));
    expect(await view.tokenStore.getRefreshToken()).toBeNull();
    expect(await view.tokenStore.getAccessToken()).toBeNull();
  });
});

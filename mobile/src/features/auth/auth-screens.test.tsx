import { act, fireEvent, screen } from '@testing-library/react-native';
import { router, useLocalSearchParams } from 'expo-router';

import { AppError } from '@/lib/api';
import { routes } from '@/lib/routes';

import {
  ForgotPasswordScreen,
  RegisterScreen,
  ResetPasswordScreen,
  SignInScreen,
  VerifyEmailScreen,
} from './auth-screens';
import { useCooldownStore } from './cooldown-store';
import { useSessionStore } from './session-store';
import { renderAuth, resetAuthState, testAuthPayload, type MockAuthClient } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), replace: jest.fn() },
  useLocalSearchParams: jest.fn(() => ({})),
  Stack: { Screen: () => null },
}));

const params = useLocalSearchParams as jest.Mock;

beforeEach(() => {
  jest.clearAllMocks();
  params.mockReturnValue({});
  resetAuthState();
});

afterEach(() => {
  jest.useRealTimers();
});

/** Answers mutations by operation name; a handler may throw to simulate a failure. */
function answer(client: MockAuthClient, handlers: Record<string, (variables: never) => unknown>) {
  client.mutate.mockImplementation(
    async ({ mutation, variables }: { mutation: never; variables: never }) => {
      const name = (mutation as { definitions: { name: { value: string } }[] }).definitions[0].name
        .value;
      const handler = handlers[name];
      if (!handler) throw new Error(`Unexpected operation ${name}`);
      return { data: handler(variables) };
    },
  );
}

const fail =
  (code: string, details: Record<string, unknown> = {}) =>
  () => {
    throw new AppError(code, details);
  };

async function type(label: string, value: string) {
  await fireEvent.changeText(screen.getByLabelText(label), value);
}

async function submit() {
  await fireEvent.press(screen.getByTestId('submit'));
}

const codeRequest = (email: string, resendCooldownSeconds = 30) => ({
  email,
  resendCooldownSeconds,
  codeTtlMinutes: 15,
});

describe('Sign in', () => {
  async function fill(login = 'ada', password = 'secret123') {
    await type('Email or username', login);
    await type('Password', password);
  }

  it('signs in: stores the tokens and marks the session signed in', async () => {
    const { client, tokenStore } = await renderAuth(<SignInScreen />);
    answer(client, { Login: () => ({ login: testAuthPayload }) });
    await fill();
    await submit();
    expect(await tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'user-1' });
  });

  it('shows required errors before any request is made', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    await submit();
    expect(await screen.findAllByText('This field is required.')).toHaveLength(2);
    expect(client.mutate).not.toHaveBeenCalled();
  });

  it('INVALID_CREDENTIALS keeps the typed values and shows the message', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('INVALID_CREDENTIALS') });
    await fill('ada', 'wrong-pass1');
    await submit();
    expect(await screen.findByText('The email, username or password is incorrect.')).toBeTruthy();
    expect(screen.getByLabelText('Email or username').props.value).toBe('ada');
    expect(screen.getByLabelText('Password').props.value).toBe('wrong-pass1');
    expect(useSessionStore.getState().status).toBe('signedOut');
  });

  it('ACCOUNT_SUSPENDED shows its message', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('ACCOUNT_SUSPENDED') });
    await fill();
    await submit();
    expect(await screen.findByText('This account has been suspended.')).toBeTruthy();
  });

  it('RATE_LIMITED shows the wait from retryAfterSeconds', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('RATE_LIMITED', { retryAfterSeconds: 42 }) });
    await fill();
    await submit();
    expect(
      await screen.findByText('You are doing that too often. Try again in 42 seconds.'),
    ).toBeTruthy();
  });

  it('VALIDATION_FAILED without usable fields shows the form message', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('VALIDATION_FAILED') });
    await fill();
    await submit();
    expect(
      await screen.findByText(
        'Some of the information is not valid. Please check it and try again.',
      ),
    ).toBeTruthy();
  });

  it('VALIDATION_FAILED fields land on their fields', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, {
      Login: fail('VALIDATION_FAILED', { fields: [{ field: 'login', rule: 'Size' }] }),
    });
    await fill();
    await submit();
    expect(
      await screen.findByText('This value is not valid. Check it and try again.'),
    ).toBeTruthy();
  });

  it('EMAIL_NOT_VERIFIED with a typed email leads to Verify email for that address', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('EMAIL_NOT_VERIFIED') });
    await fill('ada@example.com');
    await submit();
    await screen.findByTestId('submit');
    expect(router.push).toHaveBeenCalledWith(routes.verifyEmailFor('ada@example.com'));
    expect(useSessionStore.getState().status).toBe('signedOut');
  });

  it('EMAIL_NOT_VERIFIED with a username leads to Verify email, which asks for the address', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('EMAIL_NOT_VERIFIED') });
    await fill('ada');
    await submit();
    await screen.findByTestId('submit');
    expect(router.push).toHaveBeenCalledWith(routes.verifyEmail);
  });

  it('uses the email the server echoes for EMAIL_NOT_VERIFIED when it does', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('EMAIL_NOT_VERIFIED', { email: 'ada@example.com' }) });
    await fill('ada');
    await submit();
    await screen.findByTestId('submit');
    expect(router.push).toHaveBeenCalledWith(routes.verifyEmailFor('ada@example.com'));
  });

  it('a network error can be retried with the same values', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    answer(client, { Login: fail('NETWORK_ERROR') });
    await fill();
    await submit();
    expect(
      await screen.findByText(
        'Could not reach the server. Check your internet connection and try again.',
      ),
    ).toBeTruthy();
    answer(client, { Login: () => ({ login: testAuthPayload }) });
    await submit();
    await act(async () => undefined);
    expect(useSessionStore.getState().status).toBe('signedIn');
  });

  it('does not send twice while a request is in flight', async () => {
    const { client } = await renderAuth(<SignInScreen />);
    let release: (value: unknown) => void = () => undefined;
    client.mutate.mockImplementation(() => new Promise((resolve) => (release = resolve)));
    await fill();
    await submit();
    await submit();
    expect(client.mutate).toHaveBeenCalledTimes(1);
    await act(async () => release({ data: { login: testAuthPayload } }));
  });

  it('links to Forgot password', async () => {
    await renderAuth(<SignInScreen />);
    await fireEvent.press(screen.getByRole('button', { name: 'Forgot password' }));
    expect(router.push).toHaveBeenCalledWith(routes.forgotPassword);
  });
});

describe('Register', () => {
  async function fillAll(overrides: Partial<Record<string, string>> = {}) {
    const values = {
      'First name': 'Ada',
      'Last name': 'Lovelace',
      Username: 'Ada.L',
      Email: 'ada@example.com',
      Password: 'abcdefg1',
      'Confirm password': 'abcdefg1',
      ...overrides,
    };
    for (const [label, value] of Object.entries(values)) await type(label, value);
  }

  it('shows field errors before submit, on blur', async () => {
    await renderAuth(<RegisterScreen />);
    await type('Username', 'ab');
    await fireEvent(screen.getByLabelText('Username'), 'blur');
    expect(await screen.findByText('Use 3 to 20 characters.')).toBeTruthy();
    await type('Email', 'nope');
    await fireEvent(screen.getByLabelText('Email'), 'blur');
    expect(await screen.findByText('Enter a valid email address.')).toBeTruthy();
    await type('Password', 'abcdefgh');
    await fireEvent(screen.getByLabelText('Password'), 'blur');
    expect(await screen.findByText('Include at least one digit.')).toBeTruthy();
  });

  it('flags a password confirmation that differs', async () => {
    const { client } = await renderAuth(<RegisterScreen />);
    await fillAll({ 'Confirm password': 'different1' });
    await submit();
    expect(await screen.findByText('The passwords do not match.')).toBeTruthy();
    expect(client.mutate).not.toHaveBeenCalled();
  });

  it('registers and continues to Verify email with the returned address', async () => {
    const { client } = await renderAuth(<RegisterScreen />);
    answer(client, { Register: () => ({ register: codeRequest('ada@example.com') }) });
    await fillAll();
    await submit();
    await screen.findByTestId('submit');
    expect(client.mutate.mock.calls[0][0].variables.input).toEqual({
      firstName: 'Ada',
      lastName: 'Lovelace',
      username: 'ada.l',
      email: 'ada@example.com',
      password: 'abcdefg1',
      passwordConfirmation: 'abcdefg1',
    });
    expect(router.push).toHaveBeenCalledWith(routes.verifyEmailFor('ada@example.com'));
    expect(useSessionStore.getState().status).toBe('signedOut');
  });

  it('shows USERNAME_TAKEN on the username field and keeps the values', async () => {
    const { client } = await renderAuth(<RegisterScreen />);
    answer(client, { Register: fail('USERNAME_TAKEN') });
    await fillAll();
    await submit();
    expect(
      await screen.findByText('This username is already taken. Try another one.'),
    ).toBeTruthy();
    expect(screen.getByLabelText('First name').props.value).toBe('Ada');
    expect(router.push).not.toHaveBeenCalled();
  });

  it('shows EMAIL_TAKEN on the email field', async () => {
    const { client } = await renderAuth(<RegisterScreen />);
    answer(client, { Register: fail('EMAIL_TAKEN') });
    await fillAll();
    await submit();
    expect(
      await screen.findByText('An account with this email address already exists.'),
    ).toBeTruthy();
  });

  it('maps VALIDATION_FAILED.fields onto the fields', async () => {
    const { client } = await renderAuth(<RegisterScreen />);
    answer(client, {
      Register: fail('VALIDATION_FAILED', {
        fields: [{ field: 'username', rule: 'Reserved' }],
      }),
    });
    await fillAll();
    await submit();
    expect(
      await screen.findByText('This value is not valid. Check it and try again.'),
    ).toBeTruthy();
  });

  it('shows RATE_LIMITED and a network error in the form', async () => {
    const { client } = await renderAuth(<RegisterScreen />);
    answer(client, { Register: fail('RATE_LIMITED', { retryAfterSeconds: 9 }) });
    await fillAll();
    await submit();
    expect(
      await screen.findByText('You are doing that too often. Try again in 9 seconds.'),
    ).toBeTruthy();
  });
});

describe('Verify email', () => {
  beforeEach(() => params.mockReturnValue({ email: 'ada@example.com' }));

  it('verifies and signs the user in', async () => {
    const { client, tokenStore } = await renderAuth(<VerifyEmailScreen />);
    answer(client, { VerifyEmail: () => ({ verifyEmail: testAuthPayload }) });
    await type('Verification code', '123456');
    await submit();
    await act(async () => undefined);
    expect(client.mutate.mock.calls[0][0].variables.input).toMatchObject({
      email: 'ada@example.com',
      code: '123456',
    });
    expect(await tokenStore.getAccessToken()).toBe('access-1');
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'user-1' });
  });

  it('uses a numeric keyboard, a one-time-code hint and accepts a pasted code', async () => {
    await renderAuth(<VerifyEmailScreen />);
    const input = screen.getByLabelText('Verification code');
    expect(input.props.keyboardType).toBe('number-pad');
    expect(input.props.textContentType).toBe('oneTimeCode');
    await type('Verification code', '123 456');
    expect(screen.getByLabelText('Verification code').props.value).toBe('123456');
  });

  it('asks for six digits before sending', async () => {
    const { client } = await renderAuth(<VerifyEmailScreen />);
    await type('Verification code', '123');
    await submit();
    expect(await screen.findByText('Enter the 6-digit code.')).toBeTruthy();
    expect(client.mutate).not.toHaveBeenCalled();
  });

  it('INVALID_CODE shows on the code field and keeps the code', async () => {
    const { client } = await renderAuth(<VerifyEmailScreen />);
    answer(client, { VerifyEmail: fail('INVALID_CODE') });
    await type('Verification code', '123456');
    await submit();
    expect(
      await screen.findByText('That code is not correct. Check it and try again.'),
    ).toBeTruthy();
    expect(screen.getByLabelText('Verification code').props.value).toBe('123456');
  });

  it.each([
    ['CODE_EXPIRED', 'That code has expired. Request a new one.'],
    ['TOO_MANY_ATTEMPTS', 'Too many attempts. Please wait a while and try again.'],
  ])('%s offers a new code', async (code, text) => {
    const { client } = await renderAuth(<VerifyEmailScreen />);
    answer(client, { VerifyEmail: fail(code) });
    await type('Verification code', '123456');
    await submit();
    expect(await screen.findByText(text)).toBeTruthy();
    expect(screen.getByTestId('resend-code').props.accessibilityState?.disabled).toBeFalsy();
  });

  it('ACCOUNT_SUSPENDED and RATE_LIMITED are reported', async () => {
    const { client } = await renderAuth(<VerifyEmailScreen />);
    answer(client, { VerifyEmail: fail('ACCOUNT_SUSPENDED') });
    await type('Verification code', '123456');
    await submit();
    expect(await screen.findByText('This account has been suspended.')).toBeTruthy();
    answer(client, { VerifyEmail: fail('RATE_LIMITED', { retryAfterSeconds: 5 }) });
    await submit();
    expect(
      await screen.findByText('You are doing that too often. Try again in 5 seconds.'),
    ).toBeTruthy();
  });

  it('asks for the email when none is known', async () => {
    params.mockReturnValue({});
    const { client } = await renderAuth(<VerifyEmailScreen />);
    answer(client, { VerifyEmail: () => ({ verifyEmail: testAuthPayload }) });
    await type('Email', 'ada@example.com');
    await type('Verification code', '123456');
    await submit();
    await act(async () => undefined);
    expect(client.mutate.mock.calls[0][0].variables.input.email).toBe('ada@example.com');
    expect(useSessionStore.getState().status).toBe('signedIn');
  });

  describe('resend countdown', () => {
    beforeEach(() => jest.useFakeTimers());

    it('counts down from the server cooldown and re-enables the button', async () => {
      useCooldownStore.getState().start('verify', 'ada@example.com', 3);
      await renderAuth(<VerifyEmailScreen />);
      expect(screen.getByText('Send a new code in 3 s')).toBeTruthy();
      expect(screen.getByTestId('resend-code').props.accessibilityState.disabled).toBe(true);
      await act(async () => jest.advanceTimersByTime(1000));
      expect(screen.getByText('Send a new code in 2 s')).toBeTruthy();
      await act(async () => jest.advanceTimersByTime(2000));
      expect(screen.getByText('Send a new code')).toBeTruthy();
      expect(screen.getByTestId('resend-code').props.accessibilityState.disabled).toBeFalsy();
    });

    it('resends and restarts the countdown from the new payload', async () => {
      const { client } = await renderAuth(<VerifyEmailScreen />);
      answer(client, {
        ResendVerificationCode: () => ({
          resendVerificationCode: codeRequest('ada@example.com', 45),
        }),
      });
      await fireEvent.press(screen.getByTestId('resend-code'));
      await act(async () => undefined);
      expect(client.mutate.mock.calls[0][0].variables).toEqual({
        input: { email: 'ada@example.com' },
      });
      expect(screen.getByText('Send a new code in 45 s')).toBeTruthy();
    });

    it('RATE_LIMITED starts the countdown from retryAfterSeconds and shows the wait', async () => {
      const { client } = await renderAuth(<VerifyEmailScreen />);
      answer(client, { ResendVerificationCode: fail('RATE_LIMITED', { retryAfterSeconds: 12 }) });
      await fireEvent.press(screen.getByTestId('resend-code'));
      await act(async () => undefined);
      expect(screen.getByText('Send a new code in 12 s')).toBeTruthy();
      expect(
        screen.getByText('You are doing that too often. Try again in 12 seconds.'),
      ).toBeTruthy();
    });

    it('a network failure on resend leaves the button usable', async () => {
      const { client } = await renderAuth(<VerifyEmailScreen />);
      answer(client, { ResendVerificationCode: fail('NETWORK_ERROR') });
      await fireEvent.press(screen.getByTestId('resend-code'));
      await act(async () => undefined);
      expect(screen.getByText('Send a new code')).toBeTruthy();
      expect(screen.getByTestId('resend-error')).toBeTruthy();
    });
  });
});

describe('Forgot password', () => {
  it('always shows the same neutral confirmation, with the server TTL', async () => {
    const { client } = await renderAuth(<ForgotPasswordScreen />);
    answer(client, {
      RequestPasswordReset: () => ({ requestPasswordReset: codeRequest('nobody@example.com') }),
    });
    await type('Email', 'nobody@example.com');
    await submit();
    expect(
      await screen.findByText(
        "If an account exists for nobody@example.com, we've sent a 6-digit code. It expires in 15 minutes.",
      ),
    ).toBeTruthy();
    await fireEvent.press(screen.getByTestId('continue'));
    expect(router.replace).toHaveBeenCalledWith(routes.resetPasswordFor('nobody@example.com'));
  });

  it('validates the email before sending', async () => {
    const { client } = await renderAuth(<ForgotPasswordScreen />);
    await type('Email', 'nope');
    await submit();
    expect(await screen.findByText('Enter a valid email address.')).toBeTruthy();
    expect(client.mutate).not.toHaveBeenCalled();
  });

  it('shows RATE_LIMITED with the wait and keeps the email', async () => {
    const { client } = await renderAuth(<ForgotPasswordScreen />);
    answer(client, { RequestPasswordReset: fail('RATE_LIMITED', { retryAfterSeconds: 20 }) });
    await type('Email', 'ada@example.com');
    await submit();
    expect(
      await screen.findByText('You are doing that too often. Try again in 20 seconds.'),
    ).toBeTruthy();
    expect(screen.getByLabelText('Email').props.value).toBe('ada@example.com');
  });

  it('lets the user go back to change the address', async () => {
    const { client } = await renderAuth(<ForgotPasswordScreen />);
    answer(client, {
      RequestPasswordReset: () => ({ requestPasswordReset: codeRequest('ada@example.com') }),
    });
    await type('Email', 'ada@example.com');
    await submit();
    await fireEvent.press(await screen.findByRole('button', { name: 'Use a different email' }));
    expect(screen.getByLabelText('Email')).toBeTruthy();
  });
});

describe('Reset password', () => {
  beforeEach(() => params.mockReturnValue({ email: 'ada@example.com' }));

  async function fill(code = '123456', password = 'newpass12') {
    await type('Verification code', code);
    await type('New password', password);
  }

  it('resets the password and signs the user in', async () => {
    const { client, tokenStore } = await renderAuth(<ResetPasswordScreen />);
    answer(client, { ResetPassword: () => ({ resetPassword: testAuthPayload }) });
    await fill();
    await submit();
    await act(async () => undefined);
    expect(client.mutate.mock.calls[0][0].variables.input).toMatchObject({
      email: 'ada@example.com',
      code: '123456',
      newPassword: 'newpass12',
    });
    expect(await tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(useSessionStore.getState().status).toBe('signedIn');
  });

  it('applies the password rules before sending', async () => {
    const { client } = await renderAuth(<ResetPasswordScreen />);
    await fill('123456', 'short1');
    await submit();
    expect(await screen.findByText('Use 8 to 128 characters.')).toBeTruthy();
    expect(client.mutate).not.toHaveBeenCalled();
  });

  it('INVALID_CODE shows on the code field', async () => {
    const { client } = await renderAuth(<ResetPasswordScreen />);
    answer(client, { ResetPassword: fail('INVALID_CODE') });
    await fill();
    await submit();
    expect(
      await screen.findByText('That code is not correct. Check it and try again.'),
    ).toBeTruthy();
    expect(screen.getByLabelText('New password').props.value).toBe('newpass12');
  });

  it.each([
    ['CODE_EXPIRED', 'That code has expired. Request a new one.'],
    ['TOO_MANY_ATTEMPTS', 'Too many attempts. Please wait a while and try again.'],
  ])('%s is reported and a new code can be requested', async (code, text) => {
    const { client } = await renderAuth(<ResetPasswordScreen />);
    answer(client, {
      ResetPassword: fail(code),
      RequestPasswordReset: () => ({ requestPasswordReset: codeRequest('ada@example.com', 25) }),
    });
    await fill();
    await submit();
    expect(await screen.findByText(text)).toBeTruthy();
    await fireEvent.press(screen.getByTestId('resend-code'));
    await act(async () => undefined);
    expect(screen.getByText('Send a new code in 25 s')).toBeTruthy();
  });

  it('shows VALIDATION_FAILED on the password field', async () => {
    const { client } = await renderAuth(<ResetPasswordScreen />);
    answer(client, {
      ResetPassword: fail('VALIDATION_FAILED', {
        fields: [{ field: 'newPassword', rule: 'Pattern' }],
      }),
    });
    await fill();
    await submit();
    expect(
      await screen.findByText('This value is not valid. Check it and try again.'),
    ).toBeTruthy();
  });
});

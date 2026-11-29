import { AppError } from '@/lib/api';
import { createMemoryTokenStore } from '@/lib/storage/token-store';

import { createAuthService, type AuthClient } from './auth-service';
import { cooldownKey, useCooldownStore } from './cooldown-store';
import { createMockClient, testAuthPayload } from './test-utils';

function setup(tokens?: { accessToken: string; refreshToken: string }) {
  const client = createMockClient();
  const tokenStore = createMemoryTokenStore(tokens);
  const onSignedIn = jest.fn();
  const onSignedOut = jest.fn();
  const service = createAuthService({
    client: client as unknown as AuthClient,
    tokenStore,
    onSignedIn,
    onSignedOut,
    device: { platform: 'IOS' },
  });
  return { client, tokenStore, onSignedIn, onSignedOut, service };
}

beforeEach(() => useCooldownStore.getState().reset());
afterEach(() => jest.restoreAllMocks());

describe('sign-in adopts the account language', () => {
  it('hands the account language to the adopt hook before the session opens', async () => {
    const order: string[] = [];
    const client = createMockClient();
    const adoptLanguage = jest.fn(async () => {
      order.push('adopt');
    });
    const service = createAuthService({
      client: client as unknown as AuthClient,
      tokenStore: createMemoryTokenStore(),
      onSignedIn: () => order.push('signedIn'),
      onSignedOut: jest.fn(),
      adoptLanguage,
    });
    client.mutate.mockResolvedValue({
      data: {
        login: { ...testAuthPayload, account: { ...testAuthPayload.account, language: 'EN' } },
      },
    });
    await service.login('ada', 'secret1');
    expect(adoptLanguage).toHaveBeenCalledWith('EN');
    expect(order).toEqual(['adopt', 'signedIn']);
  });

  it.each([
    [
      'verifyEmail',
      (service: ReturnType<typeof createAuthService>) => service.verifyEmail('a@b.co', '123456'),
    ],
    [
      'resetPassword',
      (service: ReturnType<typeof createAuthService>) =>
        service.resetPassword('a@b.co', '123456', 'newpass12'),
    ],
  ])('%s adopts the language like a normal sign-in', async (name, run) => {
    const client = createMockClient();
    const adoptLanguage = jest.fn().mockResolvedValue(undefined);
    const service = createAuthService({
      client: client as unknown as AuthClient,
      tokenStore: createMemoryTokenStore(),
      onSignedIn: jest.fn(),
      onSignedOut: jest.fn(),
      adoptLanguage,
    });
    client.mutate.mockResolvedValue({
      data: {
        [name]: { ...testAuthPayload, account: { ...testAuthPayload.account, language: 'EN' } },
      },
    });
    await run(service);
    expect(adoptLanguage).toHaveBeenCalledWith('EN');
  });

  it('signs in even when adopting the language fails', async () => {
    const client = createMockClient();
    const onSignedIn = jest.fn();
    const service = createAuthService({
      client: client as unknown as AuthClient,
      tokenStore: createMemoryTokenStore(),
      onSignedIn,
      onSignedOut: jest.fn(),
      adoptLanguage: jest.fn().mockRejectedValue(new Error('storage')),
    });
    client.mutate.mockResolvedValue({
      data: {
        login: { ...testAuthPayload, account: { ...testAuthPayload.account, language: 'EN' } },
      },
    });
    await service.login('ada', 'secret1');
    expect(onSignedIn).toHaveBeenCalledWith('user-1');
  });
});

describe('sign-in operations store the session', () => {
  it('login stores both tokens and signs in with the account id', async () => {
    const { client, tokenStore, onSignedIn, service } = setup();
    client.mutate.mockResolvedValue({ data: { login: testAuthPayload } });
    await service.login('ada', 'secret1');
    expect(client.mutate.mock.calls[0][0].variables).toEqual({
      input: { login: 'ada', password: 'secret1', device: { platform: 'IOS' } },
    });
    expect(await tokenStore.getAccessToken()).toBe('access-1');
    expect(await tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(onSignedIn).toHaveBeenCalledWith('user-1');
  });

  it('verifyEmail signs in (D-046)', async () => {
    const { client, tokenStore, onSignedIn, service } = setup();
    client.mutate.mockResolvedValue({ data: { verifyEmail: testAuthPayload } });
    await service.verifyEmail('ada@example.com', '123456');
    expect(client.mutate.mock.calls[0][0].variables.input).toMatchObject({
      email: 'ada@example.com',
      code: '123456',
    });
    expect(await tokenStore.getRefreshToken()).toBe('refresh-1');
    expect(onSignedIn).toHaveBeenCalledWith('user-1');
  });

  it('resetPassword signs in (D-046)', async () => {
    const { client, tokenStore, onSignedIn, service } = setup();
    client.mutate.mockResolvedValue({ data: { resetPassword: testAuthPayload } });
    await service.resetPassword('ada@example.com', '123456', 'newpass12');
    expect(client.mutate.mock.calls[0][0].variables.input).toMatchObject({
      newPassword: 'newpass12',
    });
    expect(await tokenStore.getAccessToken()).toBe('access-1');
    expect(onSignedIn).toHaveBeenCalledWith('user-1');
  });

  it('a failed login stores nothing and does not sign in', async () => {
    const { client, tokenStore, onSignedIn, service } = setup();
    client.mutate.mockRejectedValue(new AppError('INVALID_CREDENTIALS'));
    await expect(service.login('ada', 'x')).rejects.toMatchObject({ code: 'INVALID_CREDENTIALS' });
    expect(await tokenStore.getAccessToken()).toBeNull();
    expect(onSignedIn).not.toHaveBeenCalled();
  });
});

describe('code requests', () => {
  it('register starts the countdown from the server value', async () => {
    const { client, service } = setup();
    client.mutate.mockResolvedValue({
      data: { register: { email: 'a@b.co', resendCooldownSeconds: 42, codeTtlMinutes: 15 } },
    });
    jest.spyOn(Date, 'now').mockReturnValue(1_000_000);
    await service.register({
      firstName: 'A',
      lastName: 'B',
      username: 'ab1',
      email: 'a@b.co',
      password: 'abcdefg1',
      passwordConfirmation: 'abcdefg1',
    });
    expect(useCooldownStore.getState().deadlines[cooldownKey('verify', 'a@b.co')]).toEqual({
      startedAt: 1_000_000,
      endsAt: 1_000_000 + 42_000,
    });
  });

  it('a RATE_LIMITED resend starts the countdown from retryAfterSeconds', async () => {
    const { client, service } = setup();
    client.mutate.mockRejectedValue(new AppError('RATE_LIMITED', { retryAfterSeconds: 17 }));
    jest.spyOn(Date, 'now').mockReturnValue(2_000_000);
    await expect(service.resendVerificationCode('a@b.co')).rejects.toBeTruthy();
    expect(useCooldownStore.getState().deadlines[cooldownKey('verify', 'a@b.co')]).toEqual({
      startedAt: 2_000_000,
      endsAt: 2_000_000 + 17_000,
    });
  });

  it('password reset requests use their own countdown', async () => {
    const { client, service } = setup();
    client.mutate.mockResolvedValue({
      data: {
        requestPasswordReset: { email: 'a@b.co', resendCooldownSeconds: 30, codeTtlMinutes: 15 },
      },
    });
    await service.requestPasswordReset('a@b.co');
    const { deadlines } = useCooldownStore.getState();
    expect(deadlines[cooldownKey('reset', 'a@b.co')]).toBeDefined();
    expect(deadlines[cooldownKey('verify', 'a@b.co')]).toBeUndefined();
  });
});

describe('sign out', () => {
  it('tells the server with the refresh token, clears tokens and cache, and signs out', async () => {
    const { client, tokenStore, onSignedOut, service } = setup({
      accessToken: 'a',
      refreshToken: 'r',
    });
    client.mutate.mockResolvedValue({ data: { logout: { success: true } } });
    await service.signOut();
    expect(client.mutate.mock.calls[0][0].variables).toEqual({ input: { refreshToken: 'r' } });
    expect(await tokenStore.getAccessToken()).toBeNull();
    expect(await tokenStore.getRefreshToken()).toBeNull();
    expect(client.clearStore).toHaveBeenCalledTimes(1);
    expect(onSignedOut).toHaveBeenCalledTimes(1);
  });

  it('still signs out locally when the server cannot be reached', async () => {
    const { client, tokenStore, onSignedOut, service } = setup({
      accessToken: 'a',
      refreshToken: 'r',
    });
    client.mutate.mockRejectedValue(new AppError('NETWORK_ERROR'));
    await service.signOut();
    expect(await tokenStore.getRefreshToken()).toBeNull();
    expect(client.clearStore).toHaveBeenCalled();
    expect(onSignedOut).toHaveBeenCalled();
  });

  it('without a refresh token it skips the server call', async () => {
    const { client, onSignedOut, service } = setup();
    await service.signOut();
    expect(client.mutate).not.toHaveBeenCalled();
    expect(onSignedOut).toHaveBeenCalled();
  });
});

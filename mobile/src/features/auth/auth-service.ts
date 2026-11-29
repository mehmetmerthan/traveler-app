import type { ApolloClient } from '@apollo/client';

import { AppError, normalizeError } from '@/lib/api';
import type { TokenStore } from '@/lib/storage/token-store';
import { withTimeout } from '@/lib/timeout';

import {
  ChangePasswordDocument,
  DeleteAccountDocument,
  LoginDocument,
  LogoutDocument,
  RegisterDocument,
  RequestPasswordResetDocument,
  ResendVerificationCodeDocument,
  ResetPasswordDocument,
  VerifyEmailDocument,
} from './auth-operations';
import { useCooldownStore, type CodeKind } from './cooldown-store';

/** How long sign-out waits for work that must run before the session ends (a technical limit). */
const beforeSignOutTimeoutMs = 4000;

/** The part of Apollo's client the service needs; tests pass a mock of exactly this. */
export type AuthClient = Pick<ApolloClient, 'mutate' | 'clearStore'>;

export type CodeRequest = { email: string; resendCooldownSeconds: number; codeTtlMinutes: number };

export type RegisterValues = {
  firstName: string;
  lastName: string;
  username: string;
  email: string;
  password: string;
  passwordConfirmation: string;
};

export type AuthServiceOptions = {
  client: AuthClient;
  tokenStore: TokenStore;
  /** Marks the app session as signed in (the session store). */
  onSignedIn: (userId: string) => void;
  /** Marks the app session as signed out (the session store). */
  onSignedOut: () => void;
  /**
   * Runs first when the user signs out, while the session is still valid: the push token is
   * removed from the server (BR-15.6). Best effort and bounded in time: a failure or a slow
   * network never keeps the user signed in.
   */
  beforeSignOut?: () => Promise<void>;
  /**
   * Called with the account's language (`TR` or `EN`) when a session starts. The app adopts it
   * when the device has no language choice of its own. Best effort: a failure changes nothing.
   */
  adoptLanguage?: (accountLanguage: string) => Promise<void>;
  /** Device description stored with the session; omitted when unknown. */
  device?: { label?: string; platform?: 'IOS' | 'ANDROID' };
};

/**
 * The identity operations as the screens use them. Every method resolves with the result or
 * rejects with an error that `normalizeError` understands; mapping errors to messages is the
 * screens' job. Code requests record the server's resend cooldown so every screen shows the
 * same countdown.
 */
export type AuthService = ReturnType<typeof createAuthService>;

export function createAuthService({
  client,
  tokenStore,
  onSignedIn,
  onSignedOut,
  beforeSignOut,
  adoptLanguage,
  device,
}: AuthServiceOptions) {
  async function mutate<TData>(options: Parameters<AuthClient['mutate']>[0]): Promise<TData> {
    const result = await client.mutate(options);
    if (!result.data) throw new AppError('UNKNOWN', {}, false);
    return result.data as TData;
  }

  function recordCooldown(kind: CodeKind, payload: CodeRequest): CodeRequest {
    useCooldownStore.getState().start(kind, payload.email, payload.resendCooldownSeconds);
    return payload;
  }

  async function startSession(auth: {
    accessToken: string;
    refreshToken: string;
    account: { id: string; language?: string };
  }) {
    await tokenStore.setTokens({ accessToken: auth.accessToken, refreshToken: auth.refreshToken });
    if (adoptLanguage && auth.account.language) {
      await adoptLanguage(auth.account.language).catch(() => undefined);
    }
    onSignedIn(auth.account.id);
  }

  async function runBeforeSignOut(): Promise<void> {
    if (!beforeSignOut) return;
    try {
      await withTimeout(
        beforeSignOut(),
        beforeSignOutTimeoutMs,
        () => new Error('beforeSignOut timed out'),
      );
    } catch {
      // Best effort: the token stays on the server until it moves to another account or expires.
    }
  }

  async function endLocalSession(): Promise<void> {
    await tokenStore.clear().catch(() => undefined);
    await client.clearStore().catch(() => undefined);
    useCooldownStore.getState().reset();
    onSignedOut();
  }

  return {
    async register(values: RegisterValues): Promise<CodeRequest> {
      const data = await mutate<{ register: CodeRequest }>({
        mutation: RegisterDocument,
        variables: { input: values },
      });
      return recordCooldown('verify', data.register);
    },

    async verifyEmail(email: string, code: string): Promise<void> {
      const data = await mutate<{
        verifyEmail: Parameters<typeof startSession>[0];
      }>({
        mutation: VerifyEmailDocument,
        variables: { input: { email, code, device } },
      });
      await startSession(data.verifyEmail);
    },

    async resendVerificationCode(email: string): Promise<CodeRequest> {
      try {
        const data = await mutate<{ resendVerificationCode: CodeRequest }>({
          mutation: ResendVerificationCodeDocument,
          variables: { input: { email } },
        });
        return recordCooldown('verify', data.resendVerificationCode);
      } catch (error) {
        noteRateLimit('verify', email, error);
        throw error;
      }
    },

    async login(login: string, password: string): Promise<void> {
      const data = await mutate<{ login: Parameters<typeof startSession>[0] }>({
        mutation: LoginDocument,
        variables: { input: { login, password, device } },
      });
      await startSession(data.login);
    },

    async requestPasswordReset(email: string): Promise<CodeRequest> {
      try {
        const data = await mutate<{ requestPasswordReset: CodeRequest }>({
          mutation: RequestPasswordResetDocument,
          variables: { input: { email } },
        });
        return recordCooldown('reset', data.requestPasswordReset);
      } catch (error) {
        noteRateLimit('reset', email, error);
        throw error;
      }
    },

    async resetPassword(email: string, code: string, newPassword: string): Promise<void> {
      const data = await mutate<{ resetPassword: Parameters<typeof startSession>[0] }>({
        mutation: ResetPasswordDocument,
        variables: { input: { email, code, newPassword, device } },
      });
      await startSession(data.resetPassword);
    },

    /**
     * Ends the session: the server is told on a best-effort basis (offline or an expired access
     * token must not trap the user), then tokens and cached data are removed and the app is
     * signed out.
     */
    async signOut(): Promise<void> {
      await runBeforeSignOut();
      const refreshToken = await tokenStore.getRefreshToken().catch(() => null);
      if (refreshToken) {
        try {
          await client.mutate({
            mutation: LogoutDocument,
            variables: { input: { refreshToken } },
          });
        } catch {
          // Best effort: the local sign-out below does not depend on the server's answer.
        }
      }
      await endLocalSession();
    },

    /**
     * Changes the password of the signed-in account (BR-16.4). The server ends every other
     * session (BR-16.10); this one continues. Rejects with `INVALID_CREDENTIALS` when the
     * current password is wrong.
     */
    async changePassword(currentPassword: string, newPassword: string): Promise<void> {
      await mutate({
        mutation: ChangePasswordDocument,
        variables: { input: { currentPassword, newPassword } },
      });
    },

    /**
     * Permanently deletes the account (BR-16.11). Only after the server confirmed, the session
     * ends locally: tokens and cached data are removed and the app signs out. Rejects with
     * `INVALID_CREDENTIALS` when the password is wrong; nothing is cleared then.
     */
    async deleteAccount(password: string): Promise<void> {
      await mutate({
        mutation: DeleteAccountDocument,
        variables: { input: { password } },
      });
      await endLocalSession();
    },
  };

  /** A RATE_LIMITED answer carries the wait the countdown must show. */
  function noteRateLimit(kind: CodeKind, email: string, error: unknown) {
    const { code, details } = normalizeError(error);
    const wait = details.retryAfterSeconds;
    if (code === 'RATE_LIMITED' && typeof wait === 'number' && wait > 0) {
      useCooldownStore.getState().start(kind, email, wait);
    }
  }
}

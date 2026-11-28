import type { AuthTokens, TokenStore } from '../storage/token-store';
import { normalizeError } from './errors';

/**
 * Exchanges a refresh token for a new token pair. The real call (the `refreshSession` mutation)
 * is wired by P2-03; it must NOT go through the authenticated client. It throws when the
 * server rejects the refresh token.
 */
export type TokenRefresher = (refreshToken: string) => Promise<AuthTokens>;

export type AuthSessionOptions = {
  tokenStore: TokenStore;
  refresher: TokenRefresher;
  /** Called when the session cannot be continued (no refresh token, or refresh rejected). */
  onSignedOut: () => void;
};

/**
 * Owns the token lifecycle for every authenticated request (GraphQL and REST): reading the
 * access token and refreshing it once, however many requests failed at the same time.
 */
export type AuthSession = {
  getAccessToken: () => Promise<string | null>;
  /**
   * Called after a request made with `usedToken` was answered UNAUTHENTICATED. Resolves to the
   * access token to replay with, or `null` when the request cannot be replayed (session over,
   * or the refresh could not reach the server).
   */
  refresh: (usedToken: string | null) => Promise<string | null>;
};

export function createAuthSession({
  tokenStore,
  refresher,
  onSignedOut,
}: AuthSessionOptions): AuthSession {
  let inFlight: Promise<string | null> | null = null;

  async function endSession(): Promise<null> {
    await tokenStore.clear().catch(() => undefined);
    onSignedOut();
    return null;
  }

  async function run(): Promise<string | null> {
    const refreshToken = await tokenStore.getRefreshToken();
    if (!refreshToken) return endSession();
    try {
      const tokens = await refresher(refreshToken);
      await tokenStore.setTokens(tokens);
      return tokens.accessToken;
    } catch (error) {
      // No connection is not a verdict on the session: keep the tokens, fail this request.
      if (normalizeError(error).code === 'NETWORK_ERROR') return null;
      return endSession();
    }
  }

  return {
    getAccessToken: () => tokenStore.getAccessToken(),
    async refresh(usedToken) {
      // A concurrent request already refreshed while this one was failing: use the new token.
      const current = await tokenStore.getAccessToken();
      if (current && current !== usedToken) return current;
      inFlight ??= run().finally(() => {
        inFlight = null;
      });
      return inFlight;
    },
  };
}

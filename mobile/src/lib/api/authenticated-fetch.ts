import type { AuthSession } from './auth-session';

export type AuthenticatedFetch = (url: string, init?: RequestInit) => Promise<Response>;

/**
 * `fetch` with the same token and refresh behavior as the GraphQL client, for REST endpoints
 * such as `POST /api/media` (API_CONTRACT section 8). A 401 refreshes once and replays the
 * request once. A non-2xx response is returned as is; read its `{ code, ... }` body with
 * `errorFromResponse(response)`. A replay re-sends the same body object, so pass bodies that
 * can be read twice (strings, `FormData`).
 */
export function createAuthenticatedFetch(
  session: AuthSession,
  baseFetch: typeof fetch = (...args) => fetch(...args),
): AuthenticatedFetch {
  const withToken = (init: RequestInit | undefined, token: string | null): RequestInit => {
    const headers = new Headers(init?.headers);
    if (token) headers.set('Authorization', `Bearer ${token}`);
    return { ...init, headers };
  };

  return async (url, init) => {
    const token = await session.getAccessToken();
    const response = await baseFetch(url, withToken(init, token));
    if (response.status !== 401) return response;
    const fresh = await session.refresh(token);
    if (!fresh) return response;
    return baseFetch(url, withToken(init, fresh));
  };
}

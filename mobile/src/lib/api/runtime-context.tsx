import { createContext, use, useEffect, useState, type ReactNode } from 'react';

import { apiUrl } from '../config';
import { AppError } from './errors';
import type { AuthenticatedFetch } from './authenticated-fetch';

/** What screens need from the API runtime besides Apollo: REST calls and media requests. */
export type RestAccess = {
  /** Authenticated `fetch` (token attached, one refresh and replay on 401). */
  authFetch: AuthenticatedFetch;
  /** Base URL of the REST endpoints. */
  restBaseUrl: string;
  /** The current access token, or `null` when there is none. */
  getAccessToken: () => Promise<string | null>;
};

/** Without a provider (tests, previews) REST calls fail and media requests carry no token. */
const fallback: RestAccess = {
  authFetch: () => Promise.reject(new AppError('NETWORK_ERROR')),
  restBaseUrl: apiUrl,
  getAccessToken: () => Promise.resolve(null),
};

const RestContext = createContext<RestAccess>(fallback);

/** Mounted once by the root layout with the app's API runtime. */
export function RestAccessProvider({
  value,
  children,
}: {
  value: RestAccess;
  children: ReactNode;
}) {
  return <RestContext value={value}>{children}</RestContext>;
}

export function useRestAccess(): RestAccess {
  return use(RestContext);
}

export type MediaSource = { uri: string; headers?: Record<string, string> };

function originOf(url: string): string | null {
  const match = /^(https?:\/\/[^/]+)/i.exec(url);
  return match ? match[1].toLowerCase() : null;
}

/**
 * A media URL as the server returned it. A relative URL (API_CONTRACT section 8 allows it) is
 * resolved against the API base; absolute URLs are never changed.
 */
export function resolveMediaUrl(url: string, baseUrl: string): string {
  return /^[a-z][a-z0-9+.-]*:/i.test(url)
    ? url
    : `${baseUrl}${url.startsWith('/') ? '' : '/'}${url}`;
}

/** True when `url` points at the API itself, the only place the access token may be sent to. */
export function isApiUrl(url: string, baseUrl: string): boolean {
  const origin = originOf(baseUrl);
  return origin !== null && originOf(url) === origin;
}

/**
 * Image source for a server media URL: the URL as returned plus the bearer token for requests to
 * the API (the contract lets the server require it for downloads). Other hosts never get the token.
 */
export function useMediaSource(url: string | null | undefined): MediaSource | null {
  const { restBaseUrl, getAccessToken } = useRestAccess();
  const resolved = url ? resolveMediaUrl(url, restBaseUrl) : null;
  const needsToken = resolved !== null && isApiUrl(resolved, restBaseUrl);
  const [token, setToken] = useState<string | null>(null);

  useEffect(() => {
    if (!needsToken) return undefined;
    let active = true;
    getAccessToken().then(
      (value) => {
        if (active) setToken(value);
      },
      () => undefined,
    );
    return () => {
      active = false;
    };
  }, [needsToken, getAccessToken, resolved]);

  if (!resolved) return null;
  return token && needsToken
    ? { uri: resolved, headers: { Authorization: `Bearer ${token}` } }
    : { uri: resolved };
}

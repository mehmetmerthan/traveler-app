import { ApolloClient, ApolloLink } from '@apollo/client';
import { ApolloProvider } from '@apollo/client/react';
import { MockLink } from '@apollo/client/testing';
import { act, render, waitFor } from '@testing-library/react-native';
import type { ReactElement } from 'react';
import { Observable } from 'rxjs';

import { AuthProvider } from '@/features/auth/auth-provider';
import { createAuthService, type AuthClient } from '@/features/auth/auth-service';
import { useSessionStore } from '@/features/auth/session-store';
import { unreadCountMock } from '@/features/notifications/test-utils';
import { RestAccessProvider, type RestAccess } from '@/lib/api';
import { ConnectivityProvider, createManualConnectivity } from '@/lib/connectivity';
import { createAppCache } from '@/lib/apollo';
import { initI18n } from '@/lib/i18n';
import { ImageServiceProvider, type ImageService } from '@/lib/media';
import { createMemoryTokenStore, type AuthTokens } from '@/lib/storage/token-store';
import { ThemeProvider, ToastProvider } from '@/ui';

initI18n('en');

export const account = {
  __typename: 'Account' as const,
  id: 'user-1',
  email: 'ada@example.com',
  username: 'ada',
  role: 'USER' as const,
  emailVerified: true,
  firstName: 'Ada',
  lastName: 'Lovelace',
  language: 'EN' as 'EN' | 'TR',
  createdAt: '2026-01-15T10:00:00Z',
};

export const profile = {
  __typename: 'User' as const,
  id: 'user-1',
  username: 'ada',
  firstName: 'Ada',
  lastName: 'Lovelace',
  bio: 'Collecting cities.',
  avatar: null,
  cover: null,
  isPrivate: false,
  hometown: null,
  followersCount: 12,
  followingCount: 7,
  uniquePlacesCount: 41,
  checkInsCount: 58,
  earnedBadgesCount: 0,
  totalPoints: 1280,
  socialLinks: [] as { __typename: 'SocialLink'; platform: string; url: string }[],
  viewerRelationship: 'SELF' as const,
  isContentHidden: false,
};

export type ProfileFixture = Omit<typeof profile, 'avatar' | 'cover' | 'hometown'> & {
  avatar: Photo | null;
  cover: Photo | null;
  hometown: { __typename: 'Province'; code: string; name: string; artworkKey: string } | null;
};

type Photo = {
  __typename: 'Photo';
  id: string;
  url: string;
  thumbnailUrl: string;
  width: number;
  height: number;
};

export function photo(id: string): Photo {
  return {
    __typename: 'Photo',
    id,
    url: `https://media.example.com/files/${id}`,
    thumbnailUrl: `https://media.example.com/files/${id}-thumb`,
    width: 1080,
    height: 1080,
  };
}

export function province(code: string, name: string) {
  return { __typename: 'Province' as const, code, name, artworkKey: `hometown-${code}` };
}

/** The `OwnProfile` query data; `profileOverrides` changes the profile, `accountOverrides` the account. */
export function ownProfileData(
  profileOverrides: Partial<ProfileFixture> = {},
  accountOverrides: Partial<typeof account> = {},
) {
  return { me: { ...account, ...accountOverrides, profile: { ...profile, ...profileOverrides } } };
}

/** The data every profile mutation answers with. */
export function profilePayload(
  profileOverrides: Partial<ProfileFixture> = {},
  accountOverrides: Partial<typeof account> = {},
) {
  return {
    user: { ...profile, ...profileOverrides },
    account: { ...account, ...accountOverrides },
  };
}

/**
 * A link whose answers the test releases explicitly, so loading and busy states can be asserted
 * while a request is held, regardless of machine speed (TESTING section 7).
 */
export function createGate(mocks: MockLink.MockedResponse[]) {
  const mock = new MockLink(mocks);
  const pending: (() => void)[] = [];
  const link = new ApolloLink(
    (operation) =>
      new Observable((subscriber) => {
        let inner: { unsubscribe: () => void } | undefined;
        pending.push(() => {
          inner = mock.request(operation).subscribe(subscriber);
        });
        return () => inner?.unsubscribe();
      }),
  );
  return {
    link,
    /** Waits until a request is held, then lets every held request reach the mock and answer. */
    release: async () => {
      await waitFor(() => expect(pending.length).toBeGreaterThan(0));
      await act(async () => pending.splice(0).forEach((go) => go()));
    },
    /** True while a request is held. */
    held: () => pending.length > 0,
  };
}

export type RenderApiOptions = {
  mocks: MockLink.MockedResponse[];
  imageService?: ImageService;
  rest?: Partial<RestAccess>;
  tokens?: AuthTokens;
  offline?: boolean;
};

/**
 * Renders a screen with a real Apollo client on a gated mock link, the auth service on that
 * client, REST access, an optional image service and the theme and toasts.
 */
export async function renderWithApi(
  ui: ReactElement,
  { mocks, imageService, rest, tokens, offline = false }: RenderApiOptions,
) {
  // The Home bell asks for its count wherever Home renders; a test of the badge puts its own first.
  const gate = createGate([...mocks, unreadCountMock()]);
  const client = new ApolloClient({ link: gate.link, cache: createAppCache() });
  const tokenStore = createMemoryTokenStore(tokens);
  const service = createAuthService({
    client: client as unknown as AuthClient,
    tokenStore,
    onSignedIn: (id) => useSessionStore.getState().signIn(id),
    onSignedOut: () => useSessionStore.getState().signOut(),
  });
  const restAccess: RestAccess = {
    authFetch: () => Promise.reject(new Error('authFetch not mocked')),
    restBaseUrl: 'https://api.example.com',
    getAccessToken: () => Promise.resolve('token-1'),
    ...rest,
  };
  const connectivity = createManualConnectivity(!offline);
  const tree = (
    <ThemeProvider>
      <ConnectivityProvider connectivity={connectivity.connectivity}>
        <ApolloProvider client={client}>
          <RestAccessProvider value={restAccess}>
            <AuthProvider service={service}>
              <ToastProvider>
                {imageService ? (
                  <ImageServiceProvider service={imageService}>{ui}</ImageServiceProvider>
                ) : (
                  ui
                )}
              </ToastProvider>
            </AuthProvider>
          </RestAccessProvider>
        </ApolloProvider>
      </ConnectivityProvider>
    </ThemeProvider>
  );
  const view = await render(tree);
  return { ...view, client, gate, release: gate.release, tokenStore, connectivity };
}

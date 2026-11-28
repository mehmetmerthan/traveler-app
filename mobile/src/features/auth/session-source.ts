/** What the app knows about the session when it starts. */
export type RestoredSession = { status: 'signedIn'; userId: string } | { status: 'signedOut' };

/**
 * Where the session comes from. P2-03 replaces `stubSessionSource` with the real source
 * (secure token storage plus the `me` query); the store and the auth gate stay unchanged.
 */
export type SessionSource = {
  restore: () => Promise<RestoredSession>;
};

/** Stub used until P2-03: nobody is signed in at launch. */
export const stubSessionSource: SessionSource = {
  restore: () => Promise.resolve({ status: 'signedOut' }),
};

/** Identity the development-only shortcut signs in with. Never used in production builds. */
export const devUserId = 'dev-user';

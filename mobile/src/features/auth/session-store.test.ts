import type { SessionSource } from './session-source';
import { restoreSession, useSessionStore } from './session-store';

const devUserId = 'user-1';

beforeEach(() => {
  useSessionStore.setState({ status: 'loading', userId: null });
});

const source = (result: ReturnType<SessionSource['restore']>): SessionSource => ({
  restore: () => result,
});

describe('session store', () => {
  it('starts loading with no user', () => {
    expect(useSessionStore.getState()).toMatchObject({ status: 'loading', userId: null });
  });

  it('signIn and signOut switch the state', () => {
    useSessionStore.getState().signIn(devUserId);
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: devUserId });
    useSessionStore.getState().signOut();
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedOut', userId: null });
  });

  it('restores a stored session', async () => {
    await restoreSession(source(Promise.resolve({ status: 'signedIn', userId: 'u1' })));
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'u1' });
  });

  it('restores to signed out when there is no session', async () => {
    await restoreSession(source(Promise.resolve({ status: 'signedOut' })));
    expect(useSessionStore.getState().status).toBe('signedOut');
  });

  it('marks the session unreachable and lets a retry decide it', async () => {
    await restoreSession(source(Promise.resolve({ status: 'unreachable' })));
    expect(useSessionStore.getState()).toMatchObject({ status: 'unreachable', userId: null });
    await restoreSession(source(Promise.resolve({ status: 'signedIn', userId: 'u3' })));
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'u3' });
  });

  it('treats a failing source as signed out', async () => {
    await restoreSession(source(Promise.reject(new Error('storage unreadable'))));
    expect(useSessionStore.getState().status).toBe('signedOut');
  });

  it('ignores a late answer once the session was decided', async () => {
    useSessionStore.getState().signIn('u2');
    await restoreSession(source(Promise.resolve({ status: 'signedOut' })));
    expect(useSessionStore.getState()).toMatchObject({ status: 'signedIn', userId: 'u2' });
  });
});

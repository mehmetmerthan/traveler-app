import { createMemoryTokenStore } from '../storage/token-store';
import { createAuthSession } from './auth-session';
import { createAuthenticatedFetch } from './authenticated-fetch';
import { errorFromResponse } from './errors';

function response(status: number, body: unknown = {}) {
  return new Response(JSON.stringify(body), { status });
}

describe('authenticated fetch', () => {
  it('attaches the token and returns the response', async () => {
    const baseFetch = jest.fn().mockResolvedValue(response(200, { id: 'm1' }));
    const session = createAuthSession({
      tokenStore: createMemoryTokenStore({ accessToken: 'a', refreshToken: 'r' }),
      refresher: jest.fn(),
      onSignedOut: jest.fn(),
    });
    const fetcher = createAuthenticatedFetch(session, baseFetch);
    const result = await fetcher('https://x/api/media', { method: 'POST' });
    expect(result.status).toBe(200);
    const headers = (baseFetch.mock.calls[0][1] as RequestInit).headers as Headers;
    expect(headers.get('Authorization')).toBe('Bearer a');
  });

  it('refreshes once on 401 and replays', async () => {
    const baseFetch = jest
      .fn()
      .mockResolvedValueOnce(response(401, { code: 'UNAUTHENTICATED' }))
      .mockResolvedValueOnce(response(200, { id: 'm1' }));
    const refresher = jest.fn().mockResolvedValue({ accessToken: 'b', refreshToken: 'r2' });
    const session = createAuthSession({
      tokenStore: createMemoryTokenStore({ accessToken: 'a', refreshToken: 'r' }),
      refresher,
      onSignedOut: jest.fn(),
    });
    const result = await createAuthenticatedFetch(session, baseFetch)('https://x/api/media');
    expect(result.status).toBe(200);
    expect(refresher).toHaveBeenCalledTimes(1);
    const replayHeaders = (baseFetch.mock.calls[1][1] as RequestInit).headers as Headers;
    expect(replayHeaders.get('Authorization')).toBe('Bearer b');
  });

  it('signs out and returns the 401 when the refresh fails', async () => {
    const baseFetch = jest.fn().mockResolvedValue(response(401, { code: 'UNAUTHENTICATED' }));
    const onSignedOut = jest.fn();
    const session = createAuthSession({
      tokenStore: createMemoryTokenStore({ accessToken: 'a', refreshToken: 'r' }),
      refresher: jest.fn().mockRejectedValue(new Error('no')),
      onSignedOut,
    });
    const result = await createAuthenticatedFetch(session, baseFetch)('https://x/api/media');
    expect(result.status).toBe(401);
    expect(baseFetch).toHaveBeenCalledTimes(1);
    expect(onSignedOut).toHaveBeenCalledTimes(1);
  });

  it('reads the error code and details from a REST error body', async () => {
    const error = await errorFromResponse(response(413, { code: 'MEDIA_TOO_LARGE', maxBytes: 5 }));
    expect(error.code).toBe('MEDIA_TOO_LARGE');
    expect(error.details).toEqual({ maxBytes: 5 });
    expect((await errorFromResponse(response(502, 'bad gateway'))).code).toBe('INTERNAL_ERROR');
  });
});

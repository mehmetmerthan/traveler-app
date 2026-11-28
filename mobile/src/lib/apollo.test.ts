import { parse } from 'graphql';

import { createApolloClient } from './apollo';
import { i18n, initI18n } from './i18n';

initI18n('en');

const ping = parse('query LanguageProbe { ping }');

/** The headers of the one request a client sent, with the language at the time it was sent. */
async function sentHeaders(): Promise<Headers> {
  const fetchMock = jest.fn(() =>
    Promise.resolve(
      new Response(JSON.stringify({ data: { ping: 'pong' } }), {
        status: 200,
        headers: { 'content-type': 'application/json' },
      }),
    ),
  );
  const client = createApolloClient({ uri: 'http://localhost/graphql' });
  const original = globalThis.fetch;
  globalThis.fetch = fetchMock as unknown as typeof fetch;
  try {
    await client.query({ query: ping, fetchPolicy: 'network-only' });
  } finally {
    globalThis.fetch = original;
  }
  const calls = fetchMock.mock.calls as unknown as [string, RequestInit][];
  return new Headers(calls[0][1].headers);
}

describe('Apollo client language header', () => {
  afterEach(async () => {
    await i18n.changeLanguage('en');
  });

  it('sends the current app language with each request', async () => {
    expect((await sentHeaders()).get('accept-language')).toBe('en');
    await i18n.changeLanguage('tr');
    expect((await sentHeaders()).get('accept-language')).toBe('tr');
  });
});

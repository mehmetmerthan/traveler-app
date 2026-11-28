import { ApolloClient, ApolloLink, InMemoryCache } from '@apollo/client';
import { ApolloProvider } from '@apollo/client/react';
import { MockLink } from '@apollo/client/testing';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react-native';
import { I18nextProvider } from 'react-i18next';
import { Observable } from 'rxjs';

import { initI18n } from '@/lib/i18n';

import { PingQuery } from './system-queries';
import { SystemStatusScreen } from './system-status-screen';

const i18n = initI18n('en');

const success = {
  request: { query: PingQuery },
  result: { data: { ping: 'pong', appInfo: { __typename: 'AppInfo', serverVersion: '0.1.0' } } },
};

/**
 * A link whose answer the test releases explicitly, so a loading state can be asserted while the
 * request is in flight regardless of machine speed.
 */
function createGate(mocks: MockLink.MockedResponse[]) {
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
  };
}

async function renderScreen(mocks: MockLink.MockedResponse[]) {
  const gate = createGate(mocks);
  const client = new ApolloClient({ link: gate.link, cache: new InMemoryCache() });
  const view = await render(
    <I18nextProvider i18n={i18n}>
      <ApolloProvider client={client}>
        <SystemStatusScreen />
      </ApolloProvider>
    </I18nextProvider>,
  );
  return { view, release: gate.release };
}

describe('SystemStatusScreen', () => {
  it('shows the loading state first, then the typed ping result', async () => {
    const { release } = await renderScreen([success]);
    expect(await screen.findByText('Connecting to the server…')).toBeTruthy();
    await release();

    expect(await screen.findByText('Server replied: pong')).toBeTruthy();
    expect(screen.getByText('Server version: 0.1.0')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderScreen([
      { ...success, result: undefined, error: new Error('network down') },
      success,
    ]);
    await release();

    expect(await screen.findByText('Could not reach the server')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await release();

    expect(await screen.findByText('Server replied: pong')).toBeTruthy();
  });

  it('renders in Turkish when the language is Turkish', async () => {
    await i18n.changeLanguage('tr');
    try {
      const { release } = await renderScreen([success]);
      expect(await screen.findByText('Sunucuya bağlanılıyor…')).toBeTruthy();
      await release();
      expect(await screen.findByText('Sunucu yanıt verdi: pong')).toBeTruthy();
    } finally {
      await i18n.changeLanguage('en');
    }
  });
});

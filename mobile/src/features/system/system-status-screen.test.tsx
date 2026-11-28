import { ApolloClient, InMemoryCache } from '@apollo/client';
import { ApolloProvider } from '@apollo/client/react';
import { MockLink } from '@apollo/client/testing';
import { fireEvent, render, screen } from '@testing-library/react-native';
import { I18nextProvider } from 'react-i18next';

import { initI18n } from '@/lib/i18n';

import { PingQuery } from './system-queries';
import { SystemStatusScreen } from './system-status-screen';

const i18n = initI18n('en');

const success = {
  request: { query: PingQuery },
  result: { data: { ping: 'pong', appInfo: { __typename: 'AppInfo', serverVersion: '0.1.0' } } },
  delay: 10,
};

function renderScreen(mocks: MockLink.MockedResponse[]) {
  const client = new ApolloClient({ link: new MockLink(mocks), cache: new InMemoryCache() });
  return render(
    <I18nextProvider i18n={i18n}>
      <ApolloProvider client={client}>
        <SystemStatusScreen />
      </ApolloProvider>
    </I18nextProvider>,
  );
}

describe('SystemStatusScreen', () => {
  it('shows the loading state first, then the typed ping result', async () => {
    await renderScreen([success]);
    expect(screen.getByText('Connecting to the server…')).toBeTruthy();

    expect(await screen.findByText('Server replied: pong')).toBeTruthy();
    expect(screen.getByText('Server version: 0.1.0')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    await renderScreen([
      { ...success, result: undefined, error: new Error('network down') },
      success,
    ]);

    expect(await screen.findByText('Could not reach the server')).toBeTruthy();
    fireEvent.press(screen.getByRole('button', { name: 'Try again' }));

    expect(await screen.findByText('Server replied: pong')).toBeTruthy();
  });

  it('renders in Turkish when the language is Turkish', async () => {
    await i18n.changeLanguage('tr');
    try {
      await renderScreen([success]);
      expect(screen.getByText('Sunucuya bağlanılıyor…')).toBeTruthy();
      expect(await screen.findByText('Sunucu yanıt verdi: pong')).toBeTruthy();
    } finally {
      await i18n.changeLanguage('en');
    }
  });
});

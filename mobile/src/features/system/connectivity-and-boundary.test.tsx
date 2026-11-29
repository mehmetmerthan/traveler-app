import { ApolloClient, InMemoryCache } from '@apollo/client';
import { ApolloProvider } from '@apollo/client/react';
import { act, fireEvent, render, screen } from '@testing-library/react-native';
import { useState } from 'react';
import { I18nextProvider } from 'react-i18next';
import { Text as NativeText } from 'react-native';

import { createManualConnectivity } from '@/lib/connectivity/connectivity';
import { createGate } from '@/features/profile/test-utils';
import { ConnectivityProvider, useIsOffline, useOnReconnect } from '@/lib/connectivity';
import { initI18n } from '@/lib/i18n';
import { setErrorReporter } from '@/lib/error-reporting';

import { ConnectivityBanner } from './connectivity-banner';
import { AppErrorBoundary } from './error-boundary';
import { PingQuery } from './system-queries';
import { SystemStatusScreen } from './system-status-screen';

const i18n = initI18n('en');

function wrap(ui: React.ReactElement) {
  return <I18nextProvider i18n={i18n}>{ui}</I18nextProvider>;
}

describe('connectivity and the offline banner', () => {
  it('shows the banner only while the connectivity source reports offline', async () => {
    const source = createManualConnectivity(true);
    await render(
      wrap(
        <ConnectivityProvider connectivity={source.connectivity}>
          <ConnectivityBanner>
            <NativeText>content</NativeText>
          </ConnectivityBanner>
        </ConnectivityProvider>,
      ),
    );
    expect(screen.queryByTestId('offline-banner')).toBeNull();

    await act(async () => source.setOnline(false));
    expect(screen.getByTestId('offline-banner')).toBeTruthy();
    expect(screen.getByText('You are offline')).toBeTruthy();
    expect(screen.getByText('content')).toBeTruthy();

    await act(async () => source.setOnline(true));
    expect(screen.queryByTestId('offline-banner')).toBeNull();
  });

  it('starts offline when the source already reports offline', async () => {
    const source = createManualConnectivity(false);
    await render(
      wrap(
        <ConnectivityProvider connectivity={source.connectivity}>
          <ConnectivityBanner>
            <NativeText>content</NativeText>
          </ConnectivityBanner>
        </ConnectivityProvider>,
      ),
    );
    expect(await screen.findByTestId('offline-banner')).toBeTruthy();
  });

  it('unsubscribes on unmount', async () => {
    const source = createManualConnectivity(true);
    const view = await render(
      <ConnectivityProvider connectivity={source.connectivity}>
        <NativeText>x</NativeText>
      </ConnectivityProvider>,
    );
    expect(source.listenerCount()).toBe(1);
    await view.unmount();
    expect(source.listenerCount()).toBe(0);
  });

  it('is online without a provider', async () => {
    function Probe() {
      return <NativeText>{useIsOffline() ? 'offline' : 'online'}</NativeText>;
    }
    await render(<Probe />);
    expect(screen.getByText('online')).toBeTruthy();
  });

  it('useOnReconnect fires when the connection returns, not at the start or when it drops', async () => {
    const source = createManualConnectivity(true);
    const onReconnect = jest.fn();
    function Probe() {
      useOnReconnect(onReconnect);
      return null;
    }
    await render(
      <ConnectivityProvider connectivity={source.connectivity}>
        <Probe />
      </ConnectivityProvider>,
    );
    expect(onReconnect).not.toHaveBeenCalled();
    await act(async () => source.setOnline(false));
    expect(onReconnect).not.toHaveBeenCalled();
    await act(async () => source.setOnline(true));
    expect(onReconnect).toHaveBeenCalledTimes(1);
  });
});

describe('status screen offline state', () => {
  const success = {
    request: { query: PingQuery },
    result: { data: { ping: 'pong', appInfo: { __typename: 'AppInfo', serverVersion: '0.1.0' } } },
  };

  it('shows the offline state, then loads by itself when the connection returns', async () => {
    const source = createManualConnectivity(false);
    // The answer is held until the test releases it, so the offline state cannot race the reply.
    const gate = createGate([success]);
    const client = new ApolloClient({ link: gate.link, cache: new InMemoryCache() });
    await render(
      wrap(
        <ConnectivityProvider connectivity={source.connectivity}>
          <ApolloProvider client={client}>
            <SystemStatusScreen />
          </ApolloProvider>
        </ConnectivityProvider>,
      ),
    );
    expect(await screen.findByTestId('system-offline')).toBeTruthy();
    expect(screen.getByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();

    await act(async () => source.setOnline(true));
    await gate.release();
    expect(await screen.findByText('Server replied: pong')).toBeTruthy();
  });
});

describe('AppErrorBoundary', () => {
  afterEach(() => setErrorReporter(() => undefined));

  function Bomb({ explode }: { explode: boolean }) {
    if (explode) throw new Error('secret stack detail');
    return <NativeText>all good</NativeText>;
  }

  function Harness() {
    const [explode, setExplode] = useState(true);
    return (
      <AppErrorBoundary>
        <Bomb explode={explode} />
        <NativeText testID="fix" onPress={() => setExplode(false)}>
          fix
        </NativeText>
      </AppErrorBoundary>
    );
  }

  it('shows a calm localized screen, reports the error and recovers on retry', async () => {
    const reported = jest.fn();
    setErrorReporter(reported);
    jest.spyOn(console, 'error').mockImplementation(() => undefined);

    function Recoverable() {
      const [broken, setBroken] = useState(true);
      return (
        <AppErrorBoundary>
          {broken ? <Thrower onFix={() => setBroken(false)} /> : <NativeText>all good</NativeText>}
        </AppErrorBoundary>
      );
    }
    let fix: (() => void) | undefined;
    function Thrower({ onFix }: { onFix: () => void }): never {
      fix = onFix;
      throw new Error('secret stack detail');
    }

    await render(wrap(<Recoverable />));
    expect(screen.getByText('Something went wrong')).toBeTruthy();
    expect(reported).toHaveBeenCalled();

    // Retry re-mounts the children; they still throw until the cause is gone.
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    expect(screen.getByText('Something went wrong')).toBeTruthy();
    await act(async () => fix?.());
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    expect(screen.getByText('all good')).toBeTruthy();
  });

  it('shows the technical message only in development builds', async () => {
    jest.spyOn(console, 'error').mockImplementation(() => undefined);
    const original = (globalThis as { __DEV__?: boolean }).__DEV__;
    try {
      (globalThis as { __DEV__?: boolean }).__DEV__ = false;
      await render(wrap(<Harness />));
      expect(screen.getByText('Something went wrong')).toBeTruthy();
      expect(screen.queryByText('secret stack detail')).toBeNull();
    } finally {
      (globalThis as { __DEV__?: boolean }).__DEV__ = original;
    }
  });
});

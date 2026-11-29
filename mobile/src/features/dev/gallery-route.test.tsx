import { render, screen } from '@testing-library/react-native';

import { initI18n } from '@/lib/i18n';
import { ThemeProvider, ToastProvider } from '@/ui';

import GalleryRoute from '../../../app/dev/gallery';
import { DevGalleryLink } from './dev-gallery-link';

initI18n('en');

jest.mock('expo-router', () => {
  const { Text: MockText } = jest.requireActual('react-native');
  return {
    Redirect: ({ href }: { href: string }) => <MockText>{`redirect:${href}`}</MockText>,
    router: { push: jest.fn() },
  };
});

const globals = globalThis as unknown as { __DEV__: boolean };

describe('gallery route', () => {
  const original = globals.__DEV__;
  afterEach(() => {
    globals.__DEV__ = original;
  });

  it('renders the gallery in development', async () => {
    globals.__DEV__ = true;
    await render(
      <ThemeProvider>
        <ToastProvider>
          <GalleryRoute />
        </ToastProvider>
      </ThemeProvider>,
    );
    expect(screen.getByRole('header', { name: 'Gallery' })).toBeTruthy();
  });

  it('redirects home and renders no gallery content in production', async () => {
    globals.__DEV__ = false;
    await render(
      <ThemeProvider>
        <GalleryRoute />
      </ThemeProvider>,
    );
    expect(screen.getByText('redirect:/')).toBeTruthy();
    expect(screen.queryByText('Primitives')).toBeNull();
  });

  it('shows the entry link in development and nothing in production', async () => {
    globals.__DEV__ = true;
    const view = await render(
      <ThemeProvider>
        <DevGalleryLink />
      </ThemeProvider>,
    );
    expect(screen.getByRole('button', { name: 'Component gallery (dev)' })).toBeTruthy();
    globals.__DEV__ = false;
    await view.rerender(
      <ThemeProvider>
        <DevGalleryLink />
      </ThemeProvider>,
    );
    expect(screen.queryByRole('button', { name: 'Component gallery (dev)' })).toBeNull();
  });
});

import { fireEvent, render, screen } from '@testing-library/react-native';

import { initI18n } from '@/lib/i18n';
import { ThemeProvider, ToastProvider } from '@/ui';

import { GalleryScreen } from './gallery-screen';

initI18n('en');

function renderGallery() {
  return render(
    <ThemeProvider>
      <ToastProvider>
        <GalleryScreen />
      </ToastProvider>
    </ThemeProvider>,
  );
}

describe('GalleryScreen', () => {
  it('renders every section and representative components in their states', async () => {
    await renderGallery();
    for (const title of ['Primitives', 'Inputs', 'Display', 'Feedback']) {
      expect(screen.getByRole('header', { name: title })).toBeTruthy();
    }
    expect(screen.getByRole('button', { name: 'Destructive' })).toBeTruthy();
    expect(screen.getByLabelText('Password')).toBeTruthy();
    expect(screen.getByText('99+')).toBeTruthy();
    expect(screen.getByRole('radio', { name: 'Everyone' })).toBeTruthy();
    expect(screen.getByRole('tab', { name: 'Overview' })).toBeTruthy();
  });

  it('opens a dialog and a toast from its demo buttons', async () => {
    await renderGallery();
    await fireEvent.press(screen.getByRole('button', { name: 'Destructive dialog' }));
    expect(screen.getByText('Delete check-in?')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Success' }));
    expect(screen.getByText('Check-in saved')).toBeTruthy();
  });
});

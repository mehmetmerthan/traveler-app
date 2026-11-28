import { fireEvent, screen } from '@testing-library/react-native';

import { PermissionPrompt } from './permission-prompt';
import { i18n, renderUi } from './test-utils';

describe('PermissionPrompt', () => {
  const handlers = () => ({
    onAllow: jest.fn(),
    onOpenSettings: jest.fn(),
  });

  it('explains why before asking, and "Continue" asks', async () => {
    const h = handlers();
    await renderUi(<PermissionPrompt kind="location" state="undetermined" {...h} />);
    expect(screen.getByText('Location access')).toBeTruthy();
    expect(screen.getByText(/only while the app is open/)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Continue' }));
    expect(h.onAllow).toHaveBeenCalledTimes(1);
    expect(h.onOpenSettings).not.toHaveBeenCalled();
  });

  it('explains a refusal and offers to try again', async () => {
    const h = handlers();
    await renderUi(<PermissionPrompt kind="camera" state="denied" {...h} />);
    expect(screen.getByText(/Without camera access/)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    expect(h.onAllow).toHaveBeenCalledTimes(1);
  });

  it('sends a blocked permission to the settings', async () => {
    const h = handlers();
    await renderUi(<PermissionPrompt kind="notifications" state="blocked" {...h} />);
    expect(screen.getByText(/turned off for Gezgin/)).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Open settings' }));
    expect(h.onOpenSettings).toHaveBeenCalledTimes(1);
    expect(h.onAllow).not.toHaveBeenCalled();
  });

  it('offers "Not now" only when the caller allows dismissal', async () => {
    const h = handlers();
    const onNotNow = jest.fn();
    const view = await renderUi(
      <PermissionPrompt kind="photos" state="undetermined" {...h} onNotNow={onNotNow} />,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Not now' }));
    expect(onNotNow).toHaveBeenCalled();
    await view.rerender(<PermissionPrompt kind="photos" state="undetermined" {...h} />);
    expect(screen.queryByRole('button', { name: 'Not now' })).toBeNull();
  });

  it('is available in Turkish for every kind and state', async () => {
    await i18n.changeLanguage('tr');
    try {
      for (const kind of ['location', 'camera', 'photos', 'notifications'] as const) {
        for (const key of ['title', 'rationale', 'denied', 'blocked']) {
          expect(i18n.t(`permissions.${kind}.${key}`)).not.toContain('permissions.');
        }
      }
      await renderUi(<PermissionPrompt kind="location" state="blocked" {...handlers()} />);
      expect(screen.getByRole('button', { name: 'Ayarları aç' })).toBeTruthy();
    } finally {
      await i18n.changeLanguage('en');
    }
  });
});

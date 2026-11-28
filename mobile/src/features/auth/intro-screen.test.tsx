import { fireEvent, render, screen } from '@testing-library/react-native';
import { router } from 'expo-router';

import { routes } from '@/lib/routes';
import { ThemeProvider } from '@/ui';

import { IntroScreen } from './intro-screen';
import './test-utils';

jest.mock('expo-router', () => ({ router: { push: jest.fn(), replace: jest.fn() } }));

describe('Intro', () => {
  it('introduces the three main features and offers both ways in', async () => {
    await render(
      <ThemeProvider>
        <IntroScreen />
      </ThemeProvider>,
    );
    for (const key of ['checkIn', 'share', 'earn']) {
      expect(screen.getByTestId(`intro-highlight-${key}`)).toBeTruthy();
    }
    await fireEvent.press(screen.getByRole('button', { name: 'Create account' }));
    expect(router.push).toHaveBeenCalledWith(routes.register);
    await fireEvent.press(screen.getByRole('button', { name: 'Sign in' }));
    expect(router.push).toHaveBeenCalledWith(routes.signIn);
  });

  it('has no development sign-in shortcut', async () => {
    await render(
      <ThemeProvider>
        <IntroScreen />
      </ThemeProvider>,
    );
    expect(screen.queryByText(/test user/i)).toBeNull();
  });
});

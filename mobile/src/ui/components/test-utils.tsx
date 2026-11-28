import { render } from '@testing-library/react-native';
import type { ReactElement } from 'react';

import { initI18n } from '@/lib/i18n';

import { ThemeProvider } from '../theme/theme-provider';

/** English strings in component tests; the Turkish catalog is checked by i18n:check. */
export const i18n = initI18n('en');

/** Renders a component inside the theme provider (i18n is initialized on import). */
export function renderUi(ui: ReactElement) {
  return render(<ThemeProvider>{ui}</ThemeProvider>);
}

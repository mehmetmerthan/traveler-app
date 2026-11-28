import { createContext, use, type ReactNode } from 'react';

import { lightTheme, type Theme } from './theme';

/** Defaults to the light theme so components also render in tests without a provider. */
const ThemeContext = createContext<Theme>(lightTheme);

type ThemeProviderProps = {
  /** Only tests and previews pass a theme; the app uses the default. */
  theme?: Theme;
  children: ReactNode;
};

export function ThemeProvider({ theme = lightTheme, children }: ThemeProviderProps) {
  return <ThemeContext value={theme}>{children}</ThemeContext>;
}

/** The only way feature code reads styling values. */
export function useTheme(): Theme {
  return use(ThemeContext);
}

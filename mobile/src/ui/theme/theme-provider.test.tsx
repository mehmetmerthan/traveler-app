import { render, screen } from '@testing-library/react-native';
import { Text } from 'react-native';

import { lightTheme } from './theme';
import { ThemeProvider, useTheme } from './theme-provider';

function Probe() {
  const theme = useTheme();
  return <Text testID="probe">{`${theme.scheme}:${theme.colors.primary}`}</Text>;
}

describe('ThemeProvider and useTheme', () => {
  it('provides the light theme by default, with or without a provider', async () => {
    await render(<Probe />);
    expect(screen.getByTestId('probe').props.children).toBe(`light:${lightTheme.colors.primary}`);
  });

  it('lets a provider supply a different theme', async () => {
    const custom = { ...lightTheme, colors: { ...lightTheme.colors, primary: '#123456' } };
    await render(
      <ThemeProvider theme={custom}>
        <Probe />
      </ThemeProvider>,
    );
    expect(screen.getByTestId('probe').props.children).toBe('light:#123456');
  });
});

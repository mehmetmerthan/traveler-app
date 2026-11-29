import { fireEvent, screen } from '@testing-library/react-native';

import { Notice } from './notice';
import { renderUi } from './test-utils';

describe('Notice', () => {
  it('shows title, body and actions, and announces the whole message', async () => {
    const onRetry = jest.fn();
    const onOther = jest.fn();
    await renderUi(
      <Notice
        testID="notice"
        tone="danger"
        title="Too far"
        body="Move closer."
        actions={[
          { label: 'Try again', onPress: onRetry },
          { label: 'Choose another place', onPress: onOther },
        ]}
      />,
    );
    expect(screen.getByTestId('notice').props.accessibilityLabel).toBe('Too far. Move closer.');
    expect(screen.getByTestId('notice').props.accessibilityRole).toBe('alert');
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await fireEvent.press(screen.getByRole('button', { name: 'Choose another place' }));
    expect(onRetry).toHaveBeenCalledTimes(1);
    expect(onOther).toHaveBeenCalledTimes(1);
  });

  it('renders without body or actions, and ignores presses on a loading action', async () => {
    const onPress = jest.fn();
    await renderUi(
      <Notice tone="info" title="Heads up" actions={[{ label: 'Wait', onPress, loading: true }]} />,
    );
    expect(screen.getByText('Heads up')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Wait' }));
    expect(onPress).not.toHaveBeenCalled();
  });
});

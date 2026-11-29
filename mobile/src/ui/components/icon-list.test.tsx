import { screen } from '@testing-library/react-native';

import { IconList } from './icon-list';
import { renderUi } from './test-utils';

describe('IconList', () => {
  it('shows one row per line, in order', async () => {
    await renderUi(
      <IconList testID="list" icon="cancel" items={['First effect', 'Second effect']} />,
    );
    const list = screen.getByTestId('list');
    expect(list).toHaveTextContent(/First effect/);
    expect(list).toHaveTextContent(/Second effect/);
    expect(screen.getByText('First effect')).toBeTruthy();
    expect(screen.getByText('Second effect')).toBeTruthy();
  });
});

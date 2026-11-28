import { fireEvent, screen } from '@testing-library/react-native';

import { TabBar, type TabBarItem } from './tab-bar';
import { borderWidths, colors, radii, sizes } from '../theme';
import { renderUi } from './test-utils';

function item(partial: Partial<TabBarItem> & Pick<TabBarItem, 'key' | 'label'>): TabBarItem {
  return { icon: 'home-outline', onPress: jest.fn(), testID: `tab-${partial.key}`, ...partial };
}

describe('TabBar', () => {
  it('renders tabs and an emphasized action with labels and roles', async () => {
    const onAction = jest.fn();
    await renderUi(
      <TabBar
        items={[
          item({ key: 'a', label: 'Home', focused: true }),
          item({ key: 'b', label: 'Explore' }),
          item({ key: 'c', label: 'Check in', icon: 'plus', emphasis: true, onPress: onAction }),
        ]}
      />,
    );
    expect(screen.getAllByRole('tab')).toHaveLength(2);
    expect(screen.getByRole('tab', { name: 'Home' }).props.accessibilityState.selected).toBe(true);
    expect(screen.getByRole('tab', { name: 'Explore' }).props.accessibilityState.selected).toBe(
      false,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Check in' }));
    expect(onAction).toHaveBeenCalledTimes(1);
  });

  it('shows a badge only for a positive count', async () => {
    await renderUi(
      <TabBar
        items={[
          item({ key: 'a', label: 'Home', badgeCount: 3 }),
          item({ key: 'b', label: 'Explore', badgeCount: 0 }),
        ]}
      />,
    );
    expect(screen.getByText('3')).toBeTruthy();
    expect(screen.queryByText('0')).toBeNull();
  });

  it('the emphasized action is the accent disc with the surface ring at the check-in size', async () => {
    await renderUi(
      <TabBar items={[item({ key: 'c', label: 'Check in', icon: 'plus', emphasis: true })]} />,
    );
    const button = screen.getByRole('button', { name: 'Check in' });
    const style = Object.assign({}, ...[button.props.style].flat(3).filter(Boolean));
    expect(style).toMatchObject({
      width: sizes.checkInButton,
      height: sizes.checkInButton,
      borderRadius: radii.pill,
      borderWidth: borderWidths.ring,
      backgroundColor: colors.accent,
      borderColor: colors.surface,
    });
  });
});

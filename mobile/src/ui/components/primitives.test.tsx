import { act, fireEvent, screen } from '@testing-library/react-native';
import { StyleSheet, Text as NativeText, type ViewStyle } from 'react-native';

import { colors, lightTheme } from '../theme';
import { Divider } from './divider';
import { Icon } from './icon';
import { Screen } from './screen';
import { Spacer } from './spacer';
import { Surface } from './surface';
import { renderUi } from './test-utils';
import { Text } from './text';
import { Touchable } from './touchable';

function flat(testID: string): ViewStyle {
  return StyleSheet.flatten(screen.getByTestId(testID).props.style) as ViewStyle;
}

describe('Text', () => {
  it('applies the variant, the color token and the font scale cap', async () => {
    await renderUi(
      <Text testID="t" variant="title1" color="textSecondary">
        Merhaba
      </Text>,
    );
    const node = screen.getByTestId('t');
    const style = StyleSheet.flatten(node.props.style);
    expect(style.fontSize).toBe(26);
    expect(style.fontFamily).toBe('BricolageGrotesque_700Bold');
    expect(style.color).toBe(colors.textSecondary);
    expect(node.props.maxFontSizeMultiplier).toBe(lightTheme.maxFontSizeMultiplier);
  });

  it('lets fixed-size chrome lower the cap', async () => {
    await renderUi(
      <Text testID="t" maxScale={1}>
        İ
      </Text>,
    );
    expect(screen.getByTestId('t').props.maxFontSizeMultiplier).toBe(1);
  });

  it('uses tabular figures for numerals', async () => {
    await renderUi(
      <Text testID="t" variant="numeral">
        1.234
      </Text>,
    );
    expect(StyleSheet.flatten(screen.getByTestId('t').props.style).fontVariant).toEqual([
      'tabular-nums',
    ]);
  });
});

describe('Icon', () => {
  it('is hidden from assistive technology unless labelled', async () => {
    await renderUi(<Icon name="check" />);
    expect(screen.queryByRole('image')).toBeNull();
  });

  it('exposes a label when it carries meaning', async () => {
    await renderUi(<Icon name="check" accessibilityLabel="Done" />);
    expect(screen.getByLabelText('Done')).toBeTruthy();
  });
});

describe('Touchable', () => {
  it('calls onPress and exposes the disabled state', async () => {
    const onPress = jest.fn();
    await renderUi(
      <Touchable accessibilityRole="button" accessibilityLabel="Go" onPress={onPress}>
        <Text>Go</Text>
      </Touchable>,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Go' }));
    expect(onPress).toHaveBeenCalledTimes(1);
  });

  it('does not call onPress when disabled', async () => {
    const onPress = jest.fn();
    await renderUi(
      <Touchable accessibilityRole="button" accessibilityLabel="Go" disabled onPress={onPress}>
        <Text>Go</Text>
      </Touchable>,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Go' }), {});
    expect(onPress).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: 'Go' })).toBeDisabled();
  });

  it('extends a small control to the 44 pt touch target with hitSlop', async () => {
    await renderUi(
      <Touchable accessibilityRole="button" accessibilityLabel="Small" testID="small">
        <Text>x</Text>
      </Touchable>,
    );
    const node = screen.getByTestId('small');
    await act(async () => {
      await fireEvent(node, 'layout', { nativeEvent: { layout: { width: 20, height: 36 } } });
    });
    const slop = screen.getByTestId('small').props.hitSlop ?? {};
    // 20 wide needs 12 on each side; 36 high needs 4 on each side.
    expect(slop).toEqual({ left: 12, right: 12, top: 4, bottom: 4 });
  });

  it('adds no hitSlop when the control is already large enough', async () => {
    await renderUi(
      <Touchable accessibilityRole="button" accessibilityLabel="Big" testID="big">
        <Text>x</Text>
      </Touchable>,
    );
    await act(async () => {
      await fireEvent(screen.getByTestId('big'), 'layout', {
        nativeEvent: { layout: { width: 120, height: 48 } },
      });
    });
    expect(screen.getByTestId('big').props.hitSlop).toBeUndefined();
  });
});

describe('Surface', () => {
  it('applies tone, radius, padding and elevation from tokens', async () => {
    await renderUi(
      <Surface testID="s" tone="sunken" radius="md" padding="lg" elevation="low" bordered>
        <Text>x</Text>
      </Surface>,
    );
    const style = flat('s');
    expect(style.backgroundColor).toBe(colors.sunken);
    expect(style.borderRadius).toBe(lightTheme.radii.md);
    expect(style.padding).toBe(lightTheme.spacing.lg);
    expect(style.boxShadow).toBe(lightTheme.elevation.low);
    expect(style.borderColor).toBe(colors.borderSubtle);
  });

  it('has no shadow at elevation none', async () => {
    await renderUi(<Surface testID="s" />);
    expect(flat('s').boxShadow).toBeUndefined();
  });
});

describe('Divider and Spacer', () => {
  it('renders a hairline in the subtle border color', async () => {
    await renderUi(<Divider inset="lg" />);
    const style = StyleSheet.flatten(
      screen.getByTestId('divider', { includeHiddenElements: true }).props.style,
    );
    expect(style.height).toBe(lightTheme.borderWidths.hairline);
    expect(style.backgroundColor).toBe(colors.borderSubtle);
    expect(style.marginLeft).toBe(lightTheme.spacing.lg);
  });

  it('spaces by token, horizontally or vertically, or flexes', async () => {
    await renderUi(
      <>
        <Spacer size="lg" />
        <Spacer size="sm" horizontal />
        <Spacer />
      </>,
    );
    const [vertical, horizontal, flexible] = screen
      .getAllByTestId('spacer', { includeHiddenElements: true })
      .map((node) => StyleSheet.flatten(node.props.style));
    expect(vertical).toEqual({ height: lightTheme.spacing.lg });
    expect(horizontal).toEqual({ width: lightTheme.spacing.sm });
    expect(flexible).toEqual({ flex: 1 });
  });
});

describe('Screen', () => {
  it('uses the canvas background and renders children in a scroll view', async () => {
    await renderUi(
      <Screen testID="screen">
        <NativeText>Content</NativeText>
      </Screen>,
    );
    expect(flat('screen').backgroundColor).toBe(colors.canvas);
    expect(screen.getByTestId('screen-scroll')).toBeTruthy();
    expect(screen.getByText('Content')).toBeTruthy();
  });

  it('can skip scrolling for list screens and keep the surface background', async () => {
    await renderUi(
      <Screen testID="screen" scroll={false} background="surface" keyboardAvoiding>
        <NativeText>List</NativeText>
      </Screen>,
    );
    expect(screen.queryByTestId('screen-scroll')).toBeNull();
    expect(flat('screen').backgroundColor).toBe(colors.surface);
  });
});

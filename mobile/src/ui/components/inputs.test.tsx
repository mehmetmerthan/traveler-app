import { fireEvent, screen } from '@testing-library/react-native';
import { StyleSheet } from 'react-native';

import { colors, lightTheme } from '../theme';
import { Button } from './button';
import { Checkbox, Radio } from './checkbox';
import { Chip } from './chip';
import { IconButton } from './icon-button';
import { SearchField } from './search-field';
import { SegmentedControl } from './segmented-control';
import { Switch } from './switch';
import { renderUi } from './test-utils';
import { TextArea } from './text-area';
import { TextField } from './text-field';

function style(testID: string) {
  return StyleSheet.flatten(screen.getByTestId(testID).props.style);
}

describe('Button', () => {
  it.each([
    ['primary', colors.primary],
    ['secondary', colors.primarySoft],
    ['ghost', 'transparent'],
    ['destructive', colors.danger],
  ] as const)('renders the %s variant with its token background', async (variant, background) => {
    await renderUi(<Button label="Save" variant={variant} testID="b" />);
    expect(style('b').backgroundColor).toBe(background);
  });

  it('calls onPress', async () => {
    const onPress = jest.fn();
    await renderUi(<Button label="Save" onPress={onPress} />);
    await fireEvent.press(screen.getByRole('button', { name: 'Save' }));
    expect(onPress).toHaveBeenCalledTimes(1);
  });

  it('uses the size heights from the tokens and keeps 44 pt width', async () => {
    await renderUi(
      <>
        <Button label="a" size="sm" testID="sm" />
        <Button label="b" size="md" testID="md" />
        <Button label="c" size="lg" testID="lg" />
      </>,
    );
    expect(style('sm').minHeight).toBe(lightTheme.sizes.buttonHeightSm);
    expect(style('md').minHeight).toBe(lightTheme.sizes.buttonHeightMd);
    expect(style('lg').minHeight).toBe(lightTheme.sizes.buttonHeightLg);
    expect(style('sm').minWidth).toBe(lightTheme.sizes.touchTarget);
  });

  it('loading disables press, announces busy and keeps the label', async () => {
    const onPress = jest.fn();
    await renderUi(<Button label="Save" loading onPress={onPress} />);
    const button = screen.getByRole('button', { name: 'Save' });
    expect(button).toBeBusy();
    expect(button).toBeDisabled();
    await fireEvent.press(button);
    expect(onPress).not.toHaveBeenCalled();
  });

  it('disabled uses the disabled colors only and ignores presses', async () => {
    const onPress = jest.fn();
    await renderUi(<Button label="Save" disabled onPress={onPress} testID="b" />);
    expect(style('b').backgroundColor).toBe(colors.disabledBg);
    expect(style('b').opacity).toBeUndefined();
    await fireEvent.press(screen.getByRole('button', { name: 'Save' }));
    expect(onPress).not.toHaveBeenCalled();
  });

  it('shows an icon without changing its accessible name', async () => {
    await renderUi(<Button label="Share" icon="share-variant-outline" />);
    expect(screen.getByRole('button', { name: 'Share' })).toBeTruthy();
  });
});

describe('IconButton', () => {
  it('is labelled, 44 pt square and pressable', async () => {
    const onPress = jest.fn();
    await renderUi(<IconButton icon="close" label="Close" onPress={onPress} testID="ib" />);
    expect(style('ib').width).toBe(lightTheme.sizes.touchTarget);
    expect(style('ib').height).toBe(lightTheme.sizes.touchTarget);
    await fireEvent.press(screen.getByRole('button', { name: 'Close' }));
    expect(onPress).toHaveBeenCalled();
  });

  it('reflects selected and disabled state', async () => {
    await renderUi(<IconButton icon="heart-outline" label="Like" selected disabled />);
    const button = screen.getByRole('button', { name: 'Like' });
    expect(button).toBeSelected();
    expect(button).toBeDisabled();
  });
});

describe('TextField', () => {
  it('renders label and helper and reports changes', async () => {
    const onChangeText = jest.fn();
    await renderUi(
      <TextField label="Email" helper="We never share it" value="" onChangeText={onChangeText} />,
    );
    expect(screen.getByText('Email')).toBeTruthy();
    expect(screen.getByText('We never share it')).toBeTruthy();
    await fireEvent.changeText(screen.getByLabelText('Email'), 'a@b.co');
    expect(onChangeText).toHaveBeenCalledWith('a@b.co');
  });

  it('shows the error, hides the helper and exposes the error as the hint', async () => {
    await renderUi(
      <TextField label="Email" helper="Helper" error="Enter a valid email" value="x" />,
    );
    expect(screen.getByText('Enter a valid email')).toBeTruthy();
    expect(screen.queryByText('Helper')).toBeNull();
    expect(screen.getByLabelText('Email').props.accessibilityHint).toBe('Enter a valid email');
  });

  it('secure entry toggles visibility with a labelled button', async () => {
    await renderUi(<TextField label="Password" secure value="secret" />);
    expect(screen.getByLabelText('Password').props.secureTextEntry).toBe(true);
    await fireEvent.press(screen.getByRole('button', { name: 'Show password' }));
    expect(screen.getByLabelText('Password').props.secureTextEntry).toBe(false);
    expect(screen.getByRole('button', { name: 'Hide password' })).toBeTruthy();
  });

  it('disabled makes the input not editable', async () => {
    await renderUi(<TextField label="Name" disabled value="Ada" />);
    const input = screen.getByLabelText('Name');
    expect(input.props.editable).toBe(false);
    expect(input).toBeDisabled();
  });
});

describe('TextArea', () => {
  it('shows a counter against the limit given by the caller', async () => {
    await renderUi(<TextArea label="Note" value="Merhaba" limit={20} />);
    expect(screen.getByText('7 / 20')).toBeTruthy();
    expect(screen.getByLabelText('Note').props.maxLength).toBe(20);
    expect(screen.getByLabelText('Note').props.multiline).toBe(true);
  });

  it('marks the counter when the limit is reached', async () => {
    await renderUi(<TextArea label="Note" value="12345" limit={5} />);
    expect(StyleSheet.flatten(screen.getByText('5 / 5').props.style).color).toBe(colors.danger);
  });

  it('has no counter without a limit', async () => {
    await renderUi(<TextArea label="Note" value="abc" />);
    expect(screen.queryByText(/\//)).toBeNull();
  });
});

describe('SearchField', () => {
  it('shows a clear button only when there is text, and clears', async () => {
    const onChangeText = jest.fn();
    const onClear = jest.fn();
    const { rerender } = await renderUi(<SearchField value="" onChangeText={onChangeText} />);
    expect(screen.queryByRole('button', { name: 'Clear' })).toBeNull();

    await rerender(<SearchField value="ayasofya" onChangeText={onChangeText} onClear={onClear} />);
    await fireEvent.press(screen.getByRole('button', { name: 'Clear' }));
    expect(onChangeText).toHaveBeenCalledWith('');
    expect(onClear).toHaveBeenCalled();
  });

  it('submits the current text', async () => {
    const onSubmit = jest.fn();
    await renderUi(<SearchField value="kapadokya" onChangeText={jest.fn()} onSubmit={onSubmit} />);
    await fireEvent(screen.getByLabelText('Search'), 'submitEditing');
    expect(onSubmit).toHaveBeenCalledWith('kapadokya');
  });
});

describe('Switch', () => {
  it('is labelled and reports the new value', async () => {
    const onValueChange = jest.fn();
    await renderUi(<Switch label="Private account" value={false} onValueChange={onValueChange} />);
    const control = screen.getByRole('switch', { name: 'Private account' });
    await fireEvent(control, 'valueChange', true);
    expect(onValueChange).toHaveBeenCalledWith(true);
  });

  it('exposes checked and disabled state', async () => {
    await renderUi(<Switch label="Push" value disabled onValueChange={jest.fn()} />);
    const control = screen.getByRole('switch', { name: 'Push' });
    expect(control).toBeChecked();
    expect(control).toBeDisabled();
  });
});

describe('SegmentedControl', () => {
  const options = [
    { value: 'overview', label: 'Overview' },
    { value: 'checkins', label: 'Check-ins' },
  ] as const;

  it('marks the selected option and reports a change', async () => {
    const onChange = jest.fn();
    await renderUi(<SegmentedControl options={options} value="overview" onChange={onChange} />);
    expect(screen.getByRole('radio', { name: 'Overview' })).toBeChecked();
    expect(screen.getByRole('radio', { name: 'Check-ins' })).not.toBeChecked();
    await fireEvent.press(screen.getByRole('radio', { name: 'Check-ins' }));
    expect(onChange).toHaveBeenCalledWith('checkins');
  });
});

describe('Chip', () => {
  it('shows selected state and toggles through onPress', async () => {
    const onPress = jest.fn();
    await renderUi(<Chip label="Museums" selected onPress={onPress} testID="chip" />);
    expect(screen.getByRole('button', { name: 'Museums' })).toBeSelected();
    expect(style('chip').backgroundColor).toBe(colors.primarySoft);
    await fireEvent.press(screen.getByRole('button', { name: 'Museums' }));
    expect(onPress).toHaveBeenCalled();
  });

  it('unselected is on the surface with a strong outline', async () => {
    await renderUi(<Chip label="Cafes" testID="chip" />);
    expect(style('chip').backgroundColor).toBe(colors.surface);
    expect(style('chip').borderColor).toBe(colors.borderStrong);
  });
});

describe('Checkbox and Radio', () => {
  it('Checkbox toggles with its label', async () => {
    const onChange = jest.fn();
    await renderUi(<Checkbox label="Remember me" checked={false} onChange={onChange} />);
    const box = screen.getByRole('checkbox', { name: 'Remember me' });
    expect(box).not.toBeChecked();
    await fireEvent.press(box);
    expect(onChange).toHaveBeenCalledWith(true);
  });

  it('Radio reports selection and exposes checked state', async () => {
    const onSelect = jest.fn();
    await renderUi(<Radio label="Everyone" selected onSelect={onSelect} />);
    const radio = screen.getByRole('radio', { name: 'Everyone' });
    expect(radio).toBeChecked();
    await fireEvent.press(radio);
    expect(onSelect).toHaveBeenCalled();
  });

  it('disabled choices ignore presses', async () => {
    const onChange = jest.fn();
    await renderUi(<Checkbox label="Locked" checked disabled onChange={onChange} />);
    await fireEvent.press(screen.getByRole('checkbox', { name: 'Locked' }));
    expect(onChange).not.toHaveBeenCalled();
  });
});

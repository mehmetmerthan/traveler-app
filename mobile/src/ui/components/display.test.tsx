import { act, fireEvent, screen } from '@testing-library/react-native';
import { StyleSheet } from 'react-native';

import { colors, lightTheme } from '../theme';
import { Avatar } from './avatar';
import { Card } from './card';
import { CounterBadge } from './counter-badge';
import { CoverImage } from './cover-image';
import { getInitials, upperTr } from './initials';
import { ListItem } from './list-item';
import { ProgressBar } from './progress-bar';
import { RankMedal } from './rank-medal';
import { StatTile } from './stat-tile';
import { Tabs } from './tabs';
import { Tag } from './tag';
import { renderUi } from './test-utils';
import { Text } from './text';

function style(testID: string) {
  return StyleSheet.flatten(screen.getByTestId(testID).props.style);
}

describe('initials', () => {
  it.each([
    ['Ayşe Kaya', 'AK'],
    ['ayşe nur kaya', 'AK'],
    ['ışık', 'I'],
    ['ismail', 'İ'],
    ['ismail ışık', 'İI'],
    ['çağla_öz', 'ÇÖ'],
    ['  ', ''],
  ])('%s gives %s', (name, expected) => {
    expect(getInitials(name)).toBe(expected);
  });

  it('upper-cases the Turkish i pair correctly', () => {
    expect(upperTr('i')).toBe('İ');
    expect(upperTr('ı')).toBe('I');
    expect(upperTr('ş')).toBe('Ş');
  });
});

describe('Avatar', () => {
  it('shows Turkish-aware initials when there is no photo', async () => {
    await renderUi(<Avatar name="ismail ışık" />);
    expect(screen.getByText('İI')).toBeTruthy();
  });

  it('uses the size token and a pill radius', async () => {
    await renderUi(<Avatar name="Ada" size="xl" testID="a" />);
    expect(style('a').width).toBe(lightTheme.sizes.avatarXl);
    expect(style('a').borderRadius).toBe(lightTheme.radii.pill);
  });

  it('renders the photo when a uri is given and is labelled with the name', async () => {
    await renderUi(<Avatar name="Ada Lale" uri="https://example.test/a.jpg" testID="a" />);
    expect(screen.getByTestId('a-image')).toBeTruthy();
    expect(screen.getByLabelText('Ada Lale, profile photo')).toBeTruthy();
  });

  it('falls back to initials when the photo fails', async () => {
    await renderUi(<Avatar name="Ada Lale" uri="https://example.test/a.jpg" testID="a" />);
    await act(async () => {
      screen.getByTestId('a-image').props.onError({ nativeEvent: { error: 'boom' } });
    });
    expect(screen.queryByTestId('a-image')).toBeNull();
    expect(screen.getByText('AL')).toBeTruthy();
  });

  it('shows a person glyph without a name and hides when decorative', async () => {
    await renderUi(<Avatar decorative testID="a" />);
    expect(screen.queryByRole('image')).toBeNull();
  });

  it('adds a surface ring for stacks', async () => {
    await renderUi(<Avatar name="Ada" ring testID="a" />);
    expect(style('a').borderColor).toBe(colors.surface);
    expect(style('a').borderWidth).toBe(lightTheme.borderWidths.medium);
  });
});

describe('CoverImage', () => {
  it('has the cover ratio and a failure state without a uri', async () => {
    await renderUi(<CoverImage testID="c" />);
    expect(style('c').aspectRatio).toBe(lightTheme.aspectRatios.cover);
    expect(screen.getByLabelText('Image could not be loaded')).toBeTruthy();
  });

  it('renders the image and a title on the overlay scrim', async () => {
    await renderUi(
      <CoverImage
        uri="https://example.test/c.jpg"
        title="Kapadokya"
        subtitle="Nevşehir"
        testID="c"
        ratio="photo"
      />,
    );
    expect(screen.getByTestId('c-image')).toBeTruthy();
    expect(screen.getByText('Kapadokya')).toBeTruthy();
    expect(style('c').aspectRatio).toBe(lightTheme.aspectRatios.photo);
  });

  it('shows the failure state when the image errors', async () => {
    await renderUi(
      <CoverImage uri="https://example.test/c.jpg" accessibilityLabel="Photo" testID="c" />,
    );
    await act(async () => {
      screen.getByTestId('c-image').props.onError({ nativeEvent: { error: 'x' } });
    });
    expect(screen.queryByTestId('c-image')).toBeNull();
  });
});

describe('Card', () => {
  it('is a static surface by default', async () => {
    await renderUi(
      <Card testID="card">
        <Text>Inside</Text>
      </Card>,
    );
    expect(style('card').backgroundColor).toBe(colors.surface);
    expect(style('card').boxShadow).toBe(lightTheme.elevation.low);
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('becomes a button when pressable', async () => {
    const onPress = jest.fn();
    await renderUi(
      <Card onPress={onPress} accessibilityLabel="Open check-in">
        <Text>Inside</Text>
      </Card>,
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Open check-in' }));
    expect(onPress).toHaveBeenCalled();
  });
});

describe('ListItem', () => {
  it('shows title and subtitle', async () => {
    await renderUi(<ListItem title="Ayasofya" subtitle="İstanbul" icon="mosque" />);
    expect(screen.getByText('Ayasofya')).toBeTruthy();
    expect(screen.getByText('İstanbul')).toBeTruthy();
  });

  it('is a button with a full label and chevron when pressable', async () => {
    const onPress = jest.fn();
    await renderUi(<ListItem title="Ayasofya" subtitle="İstanbul" onPress={onPress} />);
    const row = screen.getByRole('button', { name: 'Ayasofya, İstanbul' });
    await fireEvent.press(row);
    expect(onPress).toHaveBeenCalled();
  });

  it('supports selected and disabled states', async () => {
    const onPress = jest.fn();
    await renderUi(<ListItem title="Row" selected disabled onPress={onPress} testID="row" />);
    expect(screen.getByRole('button', { name: 'Row' })).toBeSelected();
    expect(screen.getByRole('button', { name: 'Row' })).toBeDisabled();
    expect(style('row').backgroundColor).toBe(colors.primarySoft);
    await fireEvent.press(screen.getByRole('button', { name: 'Row' }));
    expect(onPress).not.toHaveBeenCalled();
  });

  it('renders custom trailing content instead of the chevron', async () => {
    await renderUi(<ListItem title="Row" onPress={jest.fn()} trailing={<Text>12</Text>} />);
    expect(screen.getByText('12')).toBeTruthy();
  });
});

describe('StatTile', () => {
  it('formats numbers for the language and labels the tile', async () => {
    await renderUi(<StatTile value={12345} label="Points" />);
    expect(screen.getByText('12,345')).toBeTruthy();
    expect(screen.getByLabelText('Points: 12,345')).toBeTruthy();
  });

  it('shows string values as given', async () => {
    await renderUi(<StatTile value="7 / 81" label="Provinces" />);
    expect(screen.getByText('7 / 81')).toBeTruthy();
  });
});

describe('StatTile as a button', () => {
  it('is one control with the same label when it has an action', async () => {
    const onPress = jest.fn();
    await renderUi(
      <StatTile
        value={12}
        label="Followers"
        onPress={onPress}
        accessibilityHint="Opens the list"
      />,
    );
    const tile = screen.getByRole('button', { name: 'Followers: 12' });
    expect(tile.props.accessibilityHint).toBe('Opens the list');
    await fireEvent.press(tile);
    expect(onPress).toHaveBeenCalledTimes(1);
    expect(screen.getAllByLabelText('Followers: 12')).toHaveLength(1);
  });
});

describe('Tag', () => {
  it.each([
    ['neutral', colors.sunken],
    ['primary', colors.primarySoft],
    ['accent', colors.accentSoft],
    ['success', colors.successSoft],
    ['warning', colors.warningSoft],
    ['danger', colors.dangerSoft],
    ['info', colors.infoSoft],
  ] as const)('%s tone uses its soft background', async (tone, background) => {
    await renderUi(<Tag label="Tag" tone={tone} testID="tag" />);
    expect(style('tag').backgroundColor).toBe(background);
  });
});

describe('ProgressBar', () => {
  it('fills proportionally and exposes the value', async () => {
    await renderUi(<ProgressBar value={3} max={4} accessibilityLabel="Museums" testID="p" />);
    expect(style('p-fill').width).toBe('75%');
    const bar = screen.getByRole('progressbar', { name: 'Museums' });
    expect(bar.props.accessibilityValue).toEqual({ min: 0, max: 4, now: 3, text: '75 percent' });
  });

  it('clamps out-of-range values', async () => {
    await renderUi(<ProgressBar value={9} max={4} testID="p" />);
    expect(style('p-fill').width).toBe('100%');
  });

  it('treats a non-positive max as one', async () => {
    await renderUi(<ProgressBar value={0.5} max={0} testID="p" />);
    expect(style('p-fill').width).toBe('50%');
  });
});

describe('CounterBadge', () => {
  it('shows the count and announces it', async () => {
    await renderUi(<CounterBadge count={7} />);
    expect(screen.getByText('7')).toBeTruthy();
    expect(screen.getByLabelText('7 new')).toBeTruthy();
  });

  it('caps at 99+', async () => {
    await renderUi(<CounterBadge count={150} />);
    expect(screen.getByText('99+')).toBeTruthy();
  });

  it('honors a custom cap', async () => {
    await renderUi(<CounterBadge count={10} max={9} />);
    expect(screen.getByText('9+')).toBeTruthy();
  });

  it('renders nothing for zero unless asked', async () => {
    const { rerender } = await renderUi(<CounterBadge count={0} testID="b" />);
    expect(screen.queryByTestId('b')).toBeNull();
    await rerender(<CounterBadge count={0} showZero testID="b" />);
    expect(screen.getByText('0')).toBeTruthy();
  });
});

describe('RankMedal', () => {
  it.each([
    [1, colors.gold],
    [2, colors.silver],
    [3, colors.bronze],
  ])('rank %i is a medal in its rank color with an ink ring and a number', async (rank, fill) => {
    await renderUi(<RankMedal rank={rank} testID="m" />);
    expect(style('m').backgroundColor).toBe(fill);
    expect(style('m').borderColor).toBe(colors.onRank);
    expect(screen.getByText(String(rank))).toBeTruthy();
    expect(screen.getByLabelText(`Rank ${rank}`)).toBeTruthy();
  });

  it('lower ranks are a plain number on a sunken disc', async () => {
    await renderUi(<RankMedal rank={12} testID="m" />);
    expect(style('m').backgroundColor).toBe(colors.sunken);
    expect(style('m').borderWidth).toBeUndefined();
    expect(screen.getByText('12')).toBeTruthy();
  });
});

describe('Tabs', () => {
  const items = [
    { key: 'overview', label: 'Overview' },
    { key: 'checkins', label: 'Check-ins', count: 12 },
  ] as const;

  it('marks the active tab and switches on press', async () => {
    const onChange = jest.fn();
    await renderUi(<Tabs items={items} value="overview" onChange={onChange} />);
    expect(screen.getByRole('tab', { name: 'Overview' })).toBeSelected();
    const other = screen.getByRole('tab', { name: 'Check-ins, 12' });
    expect(other).not.toBeSelected();
    await fireEvent.press(other);
    expect(onChange).toHaveBeenCalledWith('checkins');
  });
});

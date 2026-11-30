import { fireEvent, screen, within } from '@testing-library/react-native';
import { Text } from 'react-native';
import { router } from 'expo-router';

import { photo, renderWithApi } from '@/features/profile/test-utils';
import { routes } from '@/lib/routes';

import { CheckInCard } from './check-in-card';
import { checkInFixture } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

beforeEach(() => jest.clearAllMocks());
afterEach(() => jest.restoreAllMocks());

/** The relative time reads the clock: pin it so the cut-off to an absolute date is deterministic. */
const clockAt = (iso: string) => jest.spyOn(Date, 'now').mockReturnValue(new Date(iso).getTime());

const layout = (width = 300) => ({ nativeEvent: { layout: { x: 0, y: 0, width, height: 225 } } });

describe('CheckInCard: who and when (FEED-2)', () => {
  it('shows the @username under the name', async () => {
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, { mocks: [] });
    expect(screen.getByTestId('check-in-c1-username')).toHaveTextContent(/^@[a-z]+$/);
  });

  it('shows the relative time and the exact date and time of a recent check-in', async () => {
    clockAt('2026-11-20T13:00:00Z');
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, { mocks: [] });
    expect(screen.getByTestId('check-in-c1-when')).toHaveTextContent('3 hours ago');
    expect(screen.getByTestId('check-in-c1-datetime')).toHaveTextContent(
      /Nov 20, 2026 at [0-9]{1,2}:[0-9]{2}\s?(AM|PM)/,
    );
  });

  it('puts the username, the relative time and the exact time in the accessibility labels', async () => {
    clockAt('2026-11-20T13:00:00Z');
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, { mocks: [] });
    const label = screen.getByTestId('check-in-c1-open').props.accessibilityLabel as string;
    expect(label).toMatch(/^Open check-in by Ada Lovelace, @[a-z]+, 3 hours ago, Nov 20, 2026 at /);
  });

  it('shows the exact date and time once, without a relative text, after four weeks', async () => {
    clockAt('2027-02-01T00:00:00Z');
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, { mocks: [] });
    expect(screen.queryByTestId('check-in-c1-when')).toBeNull();
    expect(screen.getByTestId('check-in-c1-datetime')).toHaveTextContent(/Nov 20, 2026 at /);
  });

  it('puts the same words in the author link label', async () => {
    clockAt('2026-11-20T13:00:00Z');
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} onPressAuthor={jest.fn()} />, {
      mocks: [],
    });
    expect(screen.getByTestId('check-in-c1-author-link').props.accessibilityLabel).toMatch(
      /^Ada Lovelace, @[a-z]+, 3 hours ago, Nov 20, 2026 at .*Open profile$/,
    );
  });
});

describe('CheckInCard: content', () => {
  it('shows author, relative time, caption and place with its city', async () => {
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, { mocks: [] });
    expect(screen.getByTestId('check-in-c1-author')).toHaveTextContent('Ada Lovelace');
    expect(screen.getByTestId('check-in-c1-datetime')).toBeTruthy();
    expect(screen.getByTestId('check-in-c1-caption')).toHaveTextContent('Caption of c1');
    const place = screen.getByTestId('check-in-c1-place');
    expect(within(place).getByText('Galata Tower')).toBeTruthy();
    expect(within(place).getByText('Beyoğlu, Istanbul')).toBeTruthy();
    expect(place.props.accessibilityLabel).toBe('Galata Tower, Beyoğlu, Istanbul. Open place');
  });

  it('marks an edited check-in and only an edited one', async () => {
    const { rerender } = await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, {
      mocks: [],
    });
    expect(screen.queryByTestId('check-in-c1-edited')).toBeNull();

    await rerender(
      <CheckInCard checkIn={checkInFixture('c1', { editedAt: '2026-11-21T09:00:00Z' })} />,
    );
    const marker = screen.getByTestId('check-in-c1-edited');
    expect(within(marker).getByText('Edited')).toBeTruthy();
    expect(marker.props.accessibilityLabel).toBe('This check-in was edited');
  });

  it('leaves out the place line where the place is the screen, and an absent caption', async () => {
    await renderWithApi(
      <CheckInCard checkIn={checkInFixture('c1', { caption: null })} showPlace={false} />,
      { mocks: [] },
    );
    expect(screen.queryByTestId('check-in-c1-place')).toBeNull();
    expect(screen.queryByTestId('check-in-c1-caption')).toBeNull();
    // Still a way to open it: the header.
    expect(screen.getByTestId('check-in-c1-open')).toBeTruthy();
  });

  it('clamps a long caption in lists and shows it whole on the detail', async () => {
    const { rerender } = await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, {
      mocks: [],
    });
    expect(screen.getByTestId('check-in-c1-caption').props.numberOfLines).toBe(3);
    await rerender(<CheckInCard checkIn={checkInFixture('c1')} variant="detail" />);
    expect(screen.getByTestId('check-in-c1-caption').props.numberOfLines).toBeUndefined();
  });

  it('draws the footer slot under the card body', async () => {
    await renderWithApi(
      <CheckInCard checkIn={checkInFixture('c1')} footer={<Text testID="slot">Likes</Text>} />,
      { mocks: [] },
    );
    expect(screen.getByTestId('slot')).toBeTruthy();
  });
});

describe('CheckInCard: photo variants (FEED-5)', () => {
  it('has no photo area without photos', async () => {
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} />, { mocks: [] });
    expect(screen.queryByTestId('check-in-c1-photos')).toBeNull();
  });

  it('shows one photo without paging or indicator', async () => {
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1', { photos: [photo('p1')] })} />, {
      mocks: [],
    });
    expect(screen.getByTestId('check-in-c1-photos-photo-0')).toBeTruthy();
    expect(screen.queryByTestId('check-in-c1-photos-pager')).toBeNull();
    expect(
      screen.queryByTestId('check-in-c1-photos-dots', { includeHiddenElements: true }),
    ).toBeNull();
    expect(screen.getByTestId('check-in-c1-photos-photo-0').props.accessibilityLabel).toBe(
      'Photo. Open full screen',
    );
  });

  it('pages through many photos with an indicator that follows the page', async () => {
    const photos = [photo('p1'), photo('p2'), photo('p3')];
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1', { photos })} />, { mocks: [] });
    await fireEvent(screen.getByTestId('check-in-c1-photos'), 'layout', layout());

    expect(screen.getByTestId('check-in-c1-photos-pager')).toBeTruthy();
    // The indicator is decorative for assistive technology, so it is looked up with hidden elements.
    const hidden = { includeHiddenElements: true };
    expect(screen.getAllByTestId(/-dots-\d$/, hidden)).toHaveLength(3);
    const widthOf = (page: number) =>
      [screen.getByTestId(`check-in-c1-photos-dots-${page}`, hidden).props.style].flat()[0].width;
    expect(widthOf(0)).toBeGreaterThan(widthOf(1));

    await fireEvent(screen.getByTestId('check-in-c1-photos-pager'), 'momentumScrollEnd', {
      nativeEvent: { contentOffset: { x: 600, y: 0 } },
    });
    expect(widthOf(2)).toBeGreaterThan(widthOf(0));
    expect(screen.getByTestId('check-in-c1-photos-photo-2').props.accessibilityLabel).toBe(
      'Photo 3 of 3. Open full screen',
    );
  });

  it('uses the thumbnail in lists and the display photo on the detail, as the server returned them', async () => {
    const checkIn = checkInFixture('c1', { photos: [photo('p1')] });
    const { rerender } = await renderWithApi(<CheckInCard checkIn={checkIn} />, { mocks: [] });
    const source = (id: string) => [screen.getByTestId(id).props.source].flat()[0];
    expect(source('check-in-c1-photos-photo-0-img-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/p1-thumb' }),
    );
    await rerender(<CheckInCard checkIn={checkIn} variant="detail" />);
    expect(source('check-in-c1-photos-photo-0-img-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/p1' }),
    );
  });
});

describe('CheckInCard: actions', () => {
  const withPhotos = checkInFixture('c1', { photos: [photo('p1'), photo('p2')] });

  it('opens the check-in from the header and the caption in a list', async () => {
    await renderWithApi(<CheckInCard checkIn={withPhotos} />, { mocks: [] });
    await fireEvent.press(screen.getByTestId('check-in-c1-open'));
    await fireEvent.press(screen.getByTestId('check-in-c1-caption-open'));
    expect(router.push).toHaveBeenNthCalledWith(1, routes.checkIn('c1'));
    expect(router.push).toHaveBeenNthCalledWith(2, routes.checkIn('c1'));
  });

  it('opens the place, and a photo in the full-screen viewer at that photo', async () => {
    await renderWithApi(<CheckInCard checkIn={withPhotos} />, { mocks: [] });
    await fireEvent(screen.getByTestId('check-in-c1-photos'), 'layout', layout());
    await fireEvent.press(screen.getByTestId('check-in-c1-place'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('place-1'));
    await fireEvent.press(screen.getByTestId('check-in-c1-photos-photo-1'));
    expect(router.push).toHaveBeenLastCalledWith(routes.checkInPhotos('c1', 1));
    expect(String(routes.checkInPhotos('c1', 1))).toBe('/check-in/c1/photos?index=1');
    expect(String(routes.checkInPhotos('c1'))).toBe('/check-in/c1/photos');
  });

  it('hands presses to the caller when it passes its own handlers', async () => {
    const onPress = jest.fn();
    const onPressPlace = jest.fn();
    const onOpenPhoto = jest.fn();
    await renderWithApi(
      <CheckInCard
        checkIn={withPhotos}
        onPress={onPress}
        onPressPlace={onPressPlace}
        onOpenPhoto={onOpenPhoto}
      />,
      { mocks: [] },
    );
    await fireEvent(screen.getByTestId('check-in-c1-photos'), 'layout', layout());
    await fireEvent.press(screen.getByTestId('check-in-c1-open'));
    await fireEvent.press(screen.getByTestId('check-in-c1-place'));
    await fireEvent.press(screen.getByTestId('check-in-c1-photos-photo-0'));
    expect(onPress).toHaveBeenCalledTimes(1);
    expect(onPressPlace).toHaveBeenCalledTimes(1);
    expect(onOpenPhoto).toHaveBeenCalledWith(0);
    expect(router.push).not.toHaveBeenCalled();
  });

  it('makes the author a link on the detail only when a handler is given', async () => {
    const onPressAuthor = jest.fn();
    const checkIn = checkInFixture('c1');
    const { rerender } = await renderWithApi(<CheckInCard checkIn={checkIn} variant="detail" />, {
      mocks: [],
    });
    expect(screen.queryByTestId('check-in-c1-author-link')).toBeNull();
    expect(screen.queryByTestId('check-in-c1-open')).toBeNull();

    await rerender(
      <CheckInCard checkIn={checkIn} variant="detail" onPressAuthor={onPressAuthor} />,
    );
    await fireEvent.press(screen.getByTestId('check-in-c1-author-link'));
    expect(onPressAuthor).toHaveBeenCalledTimes(1);
    expect(screen.getByTestId('check-in-c1-author-link').props.accessibilityLabel).toEqual(
      expect.stringMatching(/^Ada Lovelace, @[a-z]+, .*Open profile$/),
    );
  });

  it('never offers edit or delete itself: those follow the server on the detail screen', async () => {
    await renderWithApi(<CheckInCard checkIn={checkInFixture('c1')} variant="detail" />, {
      mocks: [],
    });
    expect(screen.queryByRole('button', { name: 'Edit' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Delete' })).toBeNull();
  });
});

import { fireEvent, screen } from '@testing-library/react-native';
import { router } from 'expo-router';
import { Dimensions } from 'react-native';

import { routes } from '@/lib/routes';
import { photo, renderWithApi } from '@/features/profile/test-utils';
import { CheckInDocument } from './checkin-operations';

import { PhotoViewer } from './photo-viewer';
import { PhotoViewerScreen } from './photo-viewer-screen';
import { checkInFixture, graphqlError } from './test-utils';

let mockParams: Record<string, string> = { checkInId: 'c1' };
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => mockParams,
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockParams = { checkInId: 'c1' };
});

const photos = [photo('p1'), photo('p2'), photo('p3')];
const sourceOf = (id: string) => [screen.getByTestId(id).props.source].flat()[0];

describe('PhotoViewer (FEED-6)', () => {
  it('shows the photos full size as the server returned them, starting at the chosen one', async () => {
    await renderWithApi(
      <PhotoViewer photos={photos} initialIndex={1} onClose={jest.fn()} testID="v" />,
      {
        mocks: [],
      },
    );
    expect(screen.getByTestId('v-pager').props.initialScrollIndex).toBe(1);
    expect(sourceOf('v-photo-1-image')).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/p2' }),
    );
    expect(screen.getByTestId('v-photo-1-image').props.contentFit).toBe('contain');
    expect(screen.getByTestId('v-position')).toHaveTextContent('2 / 3');
  });

  it('follows the page the user swipes to', async () => {
    await renderWithApi(<PhotoViewer photos={photos} onClose={jest.fn()} testID="v" />, {
      mocks: [],
    });
    const { width } = Dimensions.get('window');
    await fireEvent(screen.getByTestId('v-pager'), 'momentumScrollEnd', {
      nativeEvent: { contentOffset: { x: width * 2, y: 0 } },
    });
    expect(screen.getByTestId('v-position')).toHaveTextContent('3 / 3');
    expect(screen.getByTestId('v-position').props.accessibilityLabel).toBe('Photo 3 of 3');
  });

  it('describes each photo for assistive technology and offers a labelled close button', async () => {
    const onClose = jest.fn();
    await renderWithApi(<PhotoViewer photos={photos} onClose={onClose} testID="v" />, {
      mocks: [],
    });
    expect(screen.getByTestId('v-photo-0-image').props.accessibilityLabel).toBe(
      'Photo 1 of 3. Pinch or double tap to zoom.',
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Close photo viewer' }));
    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('shows no position counter for a single photo', async () => {
    await renderWithApi(<PhotoViewer photos={[photos[0]]} onClose={jest.fn()} testID="v" />, {
      mocks: [],
    });
    expect(screen.queryByTestId('v-position')).toBeNull();
  });
});

describe('PhotoViewer: report entry', () => {
  it('reports the photo on screen by its id, following the page the user swiped to', async () => {
    const onReport = jest.fn();
    await renderWithApi(
      <PhotoViewer photos={photos} onClose={jest.fn()} onReport={onReport} testID="v" />,
      { mocks: [] },
    );
    await fireEvent.press(screen.getByRole('button', { name: 'Report this photo' }));
    expect(onReport).toHaveBeenLastCalledWith('p1');
    const { width } = Dimensions.get('window');
    await fireEvent(screen.getByTestId('v-pager'), 'momentumScrollEnd', {
      nativeEvent: { contentOffset: { x: width, y: 0 } },
    });
    await fireEvent.press(screen.getByTestId('v-report'));
    expect(onReport).toHaveBeenLastCalledWith('p2');
  });

  it('has no report control without a handler', async () => {
    await renderWithApi(<PhotoViewer photos={photos} onClose={jest.fn()} testID="v" />, {
      mocks: [],
    });
    expect(screen.queryByTestId('v-report')).toBeNull();
  });
});

describe('PhotoViewerScreen', () => {
  const mock = (photosOf: object[]) => ({
    request: { query: CheckInDocument, variables: { id: 'c1' } },
    result: { data: { checkIn: checkInFixture('c1', { photos: photosOf }) } },
  });

  it('opens the viewer at the photo named in the route', async () => {
    mockParams = { checkInId: 'c1', index: '2' };
    const { release } = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [mock(photos)] as never,
    });
    expect(screen.getByTestId('screen-photoViewer')).toBeTruthy();
    expect(screen.getByTestId('photo-viewer-close')).toBeTruthy();
    await release();
    expect(await screen.findByTestId('screen-photoViewer-pager')).toBeTruthy();
    expect(screen.getByTestId('screen-photoViewer-pager').props.initialScrollIndex).toBe(2);
    await fireEvent.press(screen.getByTestId('screen-photoViewer-close'));
    expect(router.back).toHaveBeenCalled();
  });

  it("offers Report for photos of other people's check-ins", async () => {
    mockParams = { checkInId: 'c1', index: '1' };
    const others = {
      request: { query: CheckInDocument, variables: { id: 'c1' } },
      result: { data: { checkIn: checkInFixture('c1', { photos, viewerCanEdit: false }) } },
    };
    const view = await renderWithApi(<PhotoViewerScreen />, { mocks: [others] as never });
    await view.release();
    await fireEvent.press(await screen.findByTestId('screen-photoViewer-report'));
    expect(router.push).toHaveBeenLastCalledWith(routes.report('PHOTO', 'p2'));
  });

  it("has no Report control on the viewer's own check-in", async () => {
    const view = await renderWithApi(<PhotoViewerScreen />, { mocks: [mock(photos)] as never });
    await view.release();
    await screen.findByTestId('screen-photoViewer-pager');
    expect(screen.queryByTestId('screen-photoViewer-report')).toBeNull();
  });

  it('falls back to the first photo for a bad index', async () => {
    mockParams = { checkInId: 'c1', index: 'abc' };
    const { release } = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [mock(photos)] as never,
    });
    await release();
    expect((await screen.findByTestId('screen-photoViewer-pager')).props.initialScrollIndex).toBe(
      0,
    );
  });

  it('says so when the check-in has no photos', async () => {
    const { release } = await renderWithApi(<PhotoViewerScreen />, { mocks: [mock([])] as never });
    await release();
    expect(await screen.findByTestId('photo-viewer-gone')).toBeTruthy();
    expect(screen.getByText('No photos to show')).toBeTruthy();
  });

  it('says so when the check-in is gone, and has a retry for other failures', async () => {
    const { release } = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [
        {
          request: { query: CheckInDocument, variables: { id: 'c1' } },
          result: graphqlError('NOT_FOUND'),
        },
      ] as never,
    });
    await release();
    expect(await screen.findByTestId('photo-viewer-gone')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const { release } = await renderWithApi(<PhotoViewerScreen />, {
      mocks: [
        {
          request: { query: CheckInDocument, variables: { id: 'c1' } },
          result: graphqlError('INTERNAL_ERROR'),
        },
        mock(photos),
      ] as never,
    });
    await release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await release();
    expect(await screen.findByTestId('screen-photoViewer-pager')).toBeTruthy();
  });
});

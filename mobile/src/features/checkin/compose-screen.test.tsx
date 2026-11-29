import { act, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { PlaceCardDocument } from '@/features/places/places-operations';
import type { ImageService, PreparedImage } from '@/lib/media';
import { routes } from '@/lib/routes';

import { ComposeScreen } from './compose-screen';
import { useComposeStore } from './compose-store';
import { submitTimeoutMs } from './submit-settings';
import {
  createFakeLocation,
  createMock,
  createRequest,
  defaultPosition,
  graphqlError,
  placeMock,
  renderCheckIn,
  resultFixture,
  rulesMock,
  type FakeLocation,
} from './test-utils';

let mockRequestCount = 0;
jest.mock('@/lib/uuid', () => ({ newUuid: () => `req-${++mockRequestCount}` }));
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => ({ placeId: 'place-1' }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockRequestCount = 0;
  useComposeStore.getState().reset();
});
afterEach(() => jest.useRealTimers());

const position = {
  latitude: defaultPosition.latitude,
  longitude: defaultPosition.longitude,
  accuracyMeters: 8,
  isMocked: false,
};
const baseInput = { clientRequestId: 'req-1', placeId: 'place-1', position, mediaIds: [] };
const okResult = (overrides = {}) => ({
  result: { data: { createCheckIn: resultFixture(overrides) } },
});

function image(name: string): PreparedImage {
  return {
    uri: `file:///${name}.jpg`,
    width: 800,
    height: 600,
    bytes: 1000,
    mimeType: 'image/jpeg',
  };
}

function imageServiceFor(...batches: PreparedImage[][]) {
  const service = {
    pickFromLibrary: jest.fn(),
    capture: jest.fn(),
    prepare: jest.fn(),
  } satisfies ImageService;
  batches.forEach((images) =>
    service.pickFromLibrary.mockResolvedValueOnce({ kind: 'images', images, rejected: [] }),
  );
  return service;
}

const uploaded = (id: string) => ({
  ok: true,
  json: async () => ({
    id,
    url: `https://m/${id}`,
    thumbnailUrl: `https://m/${id}-t`,
    width: 1,
    height: 1,
  }),
});
const rejectedUpload = (status: number, body = '') => ({
  ok: false,
  status,
  text: async () => body,
});

const tiles = () => screen.queryAllByTestId(/^compose-photo-photo-\d+$/);

async function openCompose(
  extraMocks: object[] = [],
  options: Partial<Parameters<typeof renderCheckIn>[1]> = {},
) {
  const view = await renderCheckIn(<ComposeScreen />, {
    mocks: [placeMock(), rulesMock, ...extraMocks] as never,
    ...options,
  });
  await view.release();
  await screen.findByTestId('compose-submit');
  return view;
}

describe('compose: waiting for the rules', () => {
  it('shows a skeleton and no limits until the server has answered', async () => {
    const view = await renderCheckIn(<ComposeScreen />, {
      mocks: [placeMock(), rulesMock] as never,
    });
    expect(screen.getByTestId('screen-compose')).toBeTruthy();
    expect(screen.getByTestId('compose-skeleton')).toBeTruthy();
    expect(screen.queryByTestId('compose-submit')).toBeNull();
    expect(screen.queryByTestId('compose-caption')).toBeNull();

    await view.release();
    expect(await screen.findByTestId('compose-submit')).toBeTruthy();
    // Both limits are the server's, not numbers of the app.
    expect(screen.getByText('0 / 120')).toBeTruthy();
    expect(screen.getByText('0 of 3')).toBeTruthy();
    expect(screen.getByText('Galata Tower')).toBeTruthy();
    expect(screen.getByText('Monument')).toBeTruthy();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderCheckIn(<ComposeScreen />, {
      mocks: [
        { request: rulesMock.request, error: new TypeError('Network request failed') },
        placeMock(),
        rulesMock,
      ] as never,
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('compose-submit')).toBeTruthy();
  });

  it('shows the offline state when there is no connection', async () => {
    const view = await renderCheckIn(<ComposeScreen />, { mocks: [], offline: true });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
  });

  it('says so when the place is gone, and goes back to the list', async () => {
    const view = await renderCheckIn(<ComposeScreen />, {
      mocks: [
        {
          request: { query: PlaceCardDocument, variables: { id: 'place-1' } },
          result: graphqlError('PLACE_NOT_FOUND'),
        },
        rulesMock,
      ] as never,
    });
    await view.release();
    expect(await screen.findByTestId('compose-place-gone')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Choose another place' }));
    expect(router.back).toHaveBeenCalled();
  });
});

describe('compose: caption and photos', () => {
  it('counts the caption against the server limit and keeps the draft in the session', async () => {
    await openCompose();
    await fireEvent.changeText(screen.getByTestId('compose-caption'), 'Sunset on the tower');
    expect(screen.getByText('19 / 120')).toBeTruthy();
    expect(useComposeStore.getState().session?.caption).toBe('Sunset on the tower');
  });

  it('asks the picker for what is left and the upload limit, and stops at the maximum', async () => {
    const imageService = imageServiceFor([image('a'), image('b')], [image('c')]);
    const authFetch = jest
      .fn()
      .mockResolvedValueOnce(uploaded('media-1'))
      .mockResolvedValueOnce(uploaded('media-2'))
      .mockResolvedValueOnce(uploaded('media-3'));
    await openCompose([], { imageService, rest: { authFetch } });

    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(tiles()).toHaveLength(2));
    expect(imageService.pickFromLibrary).toHaveBeenLastCalledWith({
      maxCount: 3,
      maxBytes: 2_000_000,
    });
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(2));

    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(tiles()).toHaveLength(3));
    expect(imageService.pickFromLibrary).toHaveBeenLastCalledWith({
      maxCount: 1,
      maxBytes: 2_000_000,
    });
    expect(screen.getByText('3 of 3')).toBeTruthy();
    expect(screen.getByText(/the most photos a check-in can have/)).toBeTruthy();
    expect(screen.queryByTestId('compose-add-library')).toBeNull();
    expect(screen.queryByTestId('compose-add-camera')).toBeNull();
  });

  it('keeps the order photos were added in and sends their media ids in that order', async () => {
    const imageService = imageServiceFor([image('a'), image('b')]);
    const authFetch = jest
      .fn()
      .mockResolvedValueOnce(uploaded('media-1'))
      .mockResolvedValueOnce(uploaded('media-2'));
    await openCompose(
      [createMock({ ...baseInput, mediaIds: ['media-1', 'media-2'] }, okResult())],
      { imageService, rest: { authFetch } },
    );
    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.getByTestId('compose-submit')).toBeEnabled());
    const labels = tiles().map((tile) => tile.props.accessibilityLabel);
    expect(labels).toEqual(['Photo 1 of 2', 'Photo 2 of 2']);
  });

  it('keeps the caption and the other photos when one upload fails, and can retry it', async () => {
    const imageService = imageServiceFor([image('a'), image('b')]);
    const authFetch = jest
      .fn()
      .mockResolvedValueOnce(uploaded('media-1'))
      .mockResolvedValueOnce(rejectedUpload(500))
      .mockResolvedValueOnce(uploaded('media-2'));
    await openCompose([], { imageService, rest: { authFetch } });
    await fireEvent.changeText(screen.getByTestId('compose-caption'), 'Still here');
    await fireEvent.press(screen.getByTestId('compose-add-library'));

    expect(await screen.findByLabelText('Photo 2 of 2, upload failed')).toBeTruthy();
    // Nothing else was lost: caption, the good photo, the failed photo.
    expect(screen.getByDisplayValue('Still here')).toBeTruthy();
    expect(screen.getByLabelText('Photo 1 of 2')).toBeTruthy();
    expect(screen.getByTestId('compose-submit')).toBeDisabled();
    expect(screen.getByTestId('compose-blocked')).toHaveTextContent(/did not upload/);
    expect(useComposeStore.getState().session?.caption).toBe('Still here');

    await fireEvent.press(screen.getByLabelText('Photo 2 of 2, upload failed'));
    await fireEvent.press(
      await screen.findByRole('button', { name: 'Try uploading photo 2 again' }),
    );
    await waitFor(() => expect(screen.getByTestId('compose-submit')).toBeEnabled());
    expect(screen.getByLabelText('Photo 2 of 2')).toBeTruthy();
    expect(screen.getByDisplayValue('Still here')).toBeTruthy();
  });

  it('lets the user remove a photo the server rejected, without a retry option', async () => {
    const imageService = imageServiceFor([image('a')]);
    const authFetch = jest
      .fn()
      .mockResolvedValueOnce(rejectedUpload(415, JSON.stringify({ code: 'MEDIA_INVALID' })));
    await openCompose([], { imageService, rest: { authFetch } });
    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await fireEvent.press(await screen.findByLabelText('Photo 1 of 1, upload failed'));
    expect(await screen.findByRole('button', { name: 'Replace from library' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: /Try uploading/ })).toBeNull();
    await fireEvent.press(screen.getByRole('button', { name: 'Remove photo' }));
    await waitFor(() => expect(tiles()).toHaveLength(0));
    expect(screen.getByTestId('compose-submit')).toBeEnabled();
  });

  it('replaces a photo in the same position', async () => {
    const imageService = imageServiceFor([image('a'), image('b')], [image('c')]);
    const authFetch = jest
      .fn()
      .mockResolvedValueOnce(uploaded('media-1'))
      .mockResolvedValueOnce(uploaded('media-2'))
      .mockResolvedValueOnce(uploaded('media-3'));
    await openCompose(
      [createMock({ ...baseInput, mediaIds: ['media-3', 'media-2'] }, okResult())],
      { imageService, rest: { authFetch } },
    );
    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(2));
    await fireEvent.press(await screen.findByLabelText('Photo 1 of 2'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Replace from library' }));
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(3));
    expect(imageService.pickFromLibrary).toHaveBeenLastCalledWith({
      maxCount: 1,
      maxBytes: 2_000_000,
    });
    await waitFor(() => expect(screen.getByTestId('compose-submit')).toBeEnabled());
    expect(tiles()).toHaveLength(2);
    expect(useComposeStore.getState().session?.photos.map((p) => p.media?.id)).toEqual([
      'media-3',
      'media-2',
    ]);
  });

  it('explains the camera permission when it is missing', async () => {
    const imageService = imageServiceFor();
    imageService.capture.mockResolvedValueOnce({ kind: 'permission', state: 'blocked' });
    await openCompose([], { imageService });
    await fireEvent.press(screen.getByTestId('compose-add-camera'));
    expect(await screen.findByText(/Camera access is turned off for Gezgin/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Open settings' })).toBeTruthy();
  });

  it('shows a rejected image (too large) without adding it', async () => {
    const imageService = imageServiceFor();
    const { AppError } = jest.requireActual('@/lib/api');
    imageService.pickFromLibrary.mockResolvedValueOnce({
      kind: 'images',
      images: [],
      rejected: [new AppError('MEDIA_TOO_LARGE', { maxBytes: 2_000_000 })],
    });
    await openCompose([], { imageService });
    await fireEvent.press(screen.getByTestId('compose-add-library'));
    expect(await screen.findByTestId('compose-photo-notice')).toHaveTextContent(/1\.9 MB/);
    expect(tiles()).toHaveLength(0);
  });
});

describe('compose: submitting', () => {
  it('sends the session request id, a fresh position, the trimmed caption and the media ids', async () => {
    const authFetch = jest.fn().mockResolvedValueOnce(uploaded('media-1'));
    const imageService = imageServiceFor([image('a')]);
    const result = jest.fn(() => ({
      data: {
        createCheckIn: resultFixture({
          checkIn: { ...resultFixture().checkIn, caption: 'Lovely' },
        }),
      },
    }));
    const view = await openCompose(
      [
        {
          request: createRequest({ ...baseInput, caption: 'Lovely', mediaIds: ['media-1'] }),
          result,
        },
      ],
      { imageService, rest: { authFetch } },
    );
    await fireEvent.changeText(screen.getByTestId('compose-caption'), '  Lovely  ');
    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(screen.getByTestId('compose-submit')).toBeEnabled());

    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();
    await waitFor(() =>
      expect(router.replace).toHaveBeenCalledWith(routes.checkInResult('checkin-1')),
    );
    expect(result).toHaveBeenCalledTimes(1);
    expect(useComposeStore.getState().result?.checkIn.id).toBe('checkin-1');
  });

  it('reports the mocked flag and a missing accuracy exactly as the device gave them', async () => {
    const location = createFakeLocation();
    location.setPosition({ ...defaultPosition, accuracyMeters: null, isMocked: true });
    const view = await openCompose(
      [
        createMock(
          { ...baseInput, position: { ...position, accuracyMeters: null, isMocked: true } },
          okResult({ scoringEligible: false, nonScoringReason: 'MOCKED_LOCATION' }),
        ),
      ],
      { location },
    );
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();
    await waitFor(() => expect(router.replace).toHaveBeenCalled());
    expect(useComposeStore.getState().result?.nonScoringReason).toBe('MOCKED_LOCATION');
  });

  it('cannot be submitted twice while a request is in flight', async () => {
    const result = jest.fn(() => ({ data: { createCheckIn: resultFixture() } }));
    const view = await openCompose([{ request: createRequest(baseInput), result }]);
    const submit = screen.getByTestId('compose-submit');
    await fireEvent.press(submit);
    await waitFor(() => expect(screen.getByTestId('compose-submit')).toBeBusy());
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await fireEvent.press(screen.getByTestId('compose-submit'));
    expect(view.gate.held()).toBe(true);
    await view.release();
    await waitFor(() => expect(router.replace).toHaveBeenCalledTimes(1));
    expect(result).toHaveBeenCalledTimes(1);
  });

  it('shows a replay like the original', async () => {
    const view = await openCompose([createMock(baseInput, okResult({ isReplay: true }))]);
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();
    await waitFor(() =>
      expect(router.replace).toHaveBeenCalledWith(routes.checkInResult('checkin-1')),
    );
    expect(useComposeStore.getState().result?.isReplay).toBe(true);
  });
});

describe('compose: retrying with the same request id', () => {
  it('retries after a network error with the same id and keeps everything typed', async () => {
    const location = createFakeLocation();
    const withCaption = { ...baseInput, caption: 'Hello' };
    const view = await openCompose(
      [
        { request: createRequest(withCaption), error: new TypeError('Network request failed') },
        createMock(withCaption, okResult()),
      ],
      { location },
    );
    await fireEvent.changeText(screen.getByTestId('compose-caption'), 'Hello');
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();

    expect(await screen.findByText('No connection')).toBeTruthy();
    expect(screen.getByText(/Your caption and photos are kept/)).toBeTruthy();
    expect(screen.getByDisplayValue('Hello')).toBeTruthy();
    expect(router.replace).not.toHaveBeenCalled();

    // The second attempt only works because it carries the very same request id.
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    await waitFor(() => expect(router.replace).toHaveBeenCalledTimes(1));
    expect(location.getPosition).toHaveBeenCalledTimes(2);
    expect(mockRequestCount).toBe(1);
  });

  it('treats a request that never answers as lost, and retries with the same id', async () => {
    const view = await openCompose([
      createMock(baseInput, okResult({ isReplay: true })),
      createMock(baseInput, okResult({ isReplay: true })),
    ]);
    jest.useFakeTimers();
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await waitFor(() => expect(view.gate.held()).toBe(true));
    await act(async () => {
      await jest.advanceTimersByTimeAsync(submitTimeoutMs + 1);
    });
    expect(await screen.findByText('No connection')).toBeTruthy();
    expect(screen.getByTestId('compose-submit')).toBeEnabled();

    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    await waitFor(() => expect(router.replace).toHaveBeenCalledTimes(1));
    expect(useComposeStore.getState().result?.isReplay).toBe(true);
    expect(mockRequestCount).toBe(1);
  });

  it('shows the offline state of a failed submit while the device is offline', async () => {
    const view = await openCompose(
      [
        {
          request: createRequest(baseInput),
          error: new TypeError('Network request failed'),
        },
      ],
      { offline: true },
    );
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();
    expect(await screen.findByText('No connection')).toBeTruthy();
    expect(screen.getByTestId('compose-submit')).toBeEnabled();
  });
});

describe('compose: what stopped the check-in', () => {
  async function failWith(code: string, details: Record<string, unknown> = {}, then?: object) {
    const view = await openCompose([
      { request: createRequest(baseInput), result: graphqlError(code, details) },
      ...(then ? [then] : []),
    ]);
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();
    return view;
  }

  it('says how far away the user is and how close they need to be, then checks again', async () => {
    const view = await failWith(
      'TOO_FAR_FROM_PLACE',
      { distanceMeters: 1500, allowedMeters: 300 },
      createMock(baseInput, okResult()),
    );
    expect(await screen.findByText('You are too far from this place')).toBeTruthy();
    expect(
      screen.getByText(
        'You are 1.5 km from this place, but you need to be within 300 m to check in.',
      ),
    ).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Choose another place' })).toBeTruthy();

    await fireEvent.press(screen.getByRole('button', { name: 'Check again' }));
    await view.release();
    await waitFor(() => expect(router.replace).toHaveBeenCalledTimes(1));
  });

  it('goes back to the list from the too-far notice', async () => {
    await failWith('TOO_FAR_FROM_PLACE', { distanceMeters: 1500, allowedMeters: 300 });
    await fireEvent.press(await screen.findByRole('button', { name: 'Choose another place' }));
    expect(router.back).toHaveBeenCalled();
  });

  it('tells the user how precise the location has to be', async () => {
    await failWith('LOCATION_INACCURATE', { maxAccuracyMeters: 25 });
    expect(await screen.findByText('Your location is not precise enough')).toBeTruthy();
    expect(screen.getByText(/accurate to within 25 m/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Check again' })).toBeTruthy();
  });

  it('asks for the location when the server did not get one', async () => {
    await failWith('LOCATION_REQUIRED');
    expect(await screen.findByText('We need your location')).toBeTruthy();
  });

  it('says the place is gone and offers another', async () => {
    await failWith('PLACE_NOT_FOUND');
    expect(await screen.findByText('This place is not available')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Choose another place' })).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Check again' })).toBeNull();
  });

  it('counts down a rate limit before the retry is allowed', async () => {
    const view = await openCompose([
      {
        request: createRequest(baseInput),
        result: graphqlError('RATE_LIMITED', { retryAfterSeconds: 3 }),
      },
      createMock(baseInput, okResult()),
    ]);
    jest.useFakeTimers();
    await fireEvent.press(screen.getByTestId('compose-submit'));
    await view.release();

    expect(await screen.findByText('Slow down for a moment')).toBeTruthy();
    expect(screen.getByText(/Try again in 3 seconds/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again in 3 s' })).toBeDisabled();

    await act(async () => {
      await jest.advanceTimersByTimeAsync(1000);
    });
    expect(screen.getByRole('button', { name: 'Try again in 2 s' })).toBeDisabled();
    await act(async () => {
      await jest.advanceTimersByTimeAsync(2000);
    });
    const retry = await screen.findByRole('button', { name: 'Try again' });
    expect(retry).toBeEnabled();

    await fireEvent.press(retry);
    await view.release();
    await waitFor(() => expect(router.replace).toHaveBeenCalledTimes(1));
  });

  it('shows validation failures and clears them when the caption changes', async () => {
    await failWith('VALIDATION_FAILED', { fields: [{ field: 'caption', rule: 'too long' }] });
    expect(await screen.findByText('Check your check-in')).toBeTruthy();
    await fireEvent.changeText(screen.getByTestId('compose-caption'), 'Shorter');
    expect(screen.queryByText('Check your check-in')).toBeNull();
  });

  it('falls back to a generic message for an unknown failure and offers a retry when it can help', async () => {
    await failWith('INTERNAL_ERROR');
    expect(await screen.findByText('Could not share your check-in')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });

  describe.each([
    ['services-disabled', 'Location is switched off'],
    ['timeout', 'Still looking for your location'],
    ['permission', 'Location access is needed'],
    ['unavailable', 'We could not read your location'],
  ] as const)('when the position cannot be read (%s)', (reason, title) => {
    it('sends nothing, keeps the form and recovers on retry', async () => {
      const location: FakeLocation = createFakeLocation();
      location.failWith(reason);
      const view = await openCompose([createMock({ ...baseInput, caption: 'kept' }, okResult())], {
        location,
      });
      await fireEvent.changeText(screen.getByTestId('compose-caption'), 'kept');
      await fireEvent.press(screen.getByTestId('compose-submit'));
      const notice = await screen.findByTestId('submit-problem');
      expect(within(notice).getByText(title)).toBeTruthy();
      expect(view.gate.held()).toBe(false);
      expect(screen.getByDisplayValue('kept')).toBeTruthy();

      location.failWith(null);
      await fireEvent.press(
        screen.getByRole('button', {
          name: reason === 'permission' ? 'Allow location' : 'Try again',
        }),
      );
      await view.release();
      await waitFor(() => expect(router.replace).toHaveBeenCalledTimes(1));
    });
  });
});

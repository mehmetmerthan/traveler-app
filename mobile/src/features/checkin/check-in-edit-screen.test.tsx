import { fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { photo, renderWithApi, type RenderApiOptions } from '@/features/profile/test-utils';
import type { ImageService, PreparedImage } from '@/lib/media';

import { CheckInEditScreen } from './check-in-edit-screen';
import { CheckInDocument, UpdateCheckInDocument, UserCheckInsDocument } from './checkin-operations';
import { checkInFixture, connectionFixture, graphqlError, rulesMock } from './test-utils';

let mockParams: Record<string, string> = { checkInId: 'c1' };
type MockRemoval = { data: { action: unknown }; repeat: () => void };
/** What the screen last told `usePreventRemove`: whether leaving is held, and what to do then. */
const mockGuard: { prevent: boolean; callback?: (event: MockRemoval) => void } = { prevent: false };
const mockRepeat = jest.fn();
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn(), canGoBack: jest.fn(() => true) },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => mockParams,
  usePreventRemove: (prevent: boolean, callback?: (event: MockRemoval) => void) => {
    mockGuard.prevent = prevent;
    mockGuard.callback = callback;
    return () => {
      mockGuard.prevent = false;
    };
  },
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockGuard.prevent = false;
  mockGuard.callback = undefined;
  mockParams = { checkInId: 'c1' };
});

const saved = [photo('p1'), photo('p2')];

const loadMock = (overrides: Record<string, unknown> = {}) => ({
  request: { query: CheckInDocument, variables: { id: 'c1' } },
  result: { data: { checkIn: checkInFixture('c1', { photos: saved, ...overrides }) } },
});

const updateMock = (
  input: Record<string, unknown>,
  overrides: Record<string, unknown> = {},
  response: object = {},
) => ({
  request: { query: UpdateCheckInDocument, variables: { input: { checkInId: 'c1', ...input } } },
  result: {
    data: {
      updateCheckIn: {
        __typename: 'UpdateCheckInPayload',
        checkIn: checkInFixture('c1', {
          photos: saved,
          editedAt: '2026-11-29T12:00:00Z',
          ...overrides,
        }),
      },
    },
  },
  ...response,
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

const tileKeys = () =>
  screen
    .queryAllByTestId(/^compose-photo-(saved|photo)-[a-z0-9]+$/)
    .map((tile) => tile.props.testID);

async function openEdit(
  extra: object[] = [],
  options: Partial<RenderApiOptions> = {},
  loaded = loadMock(),
) {
  const view = await renderWithApi(<CheckInEditScreen />, {
    mocks: [loaded, rulesMock, ...extra] as never,
    ...options,
  });
  await view.release();
  await screen.findByTestId('check-in-edit-save');
  return view;
}

describe('edit check-in: loading the form', () => {
  it('shows a skeleton, then the caption and the saved photos in their order', async () => {
    const view = await renderWithApi(<CheckInEditScreen />, {
      mocks: [loadMock({ caption: 'Old caption' }), rulesMock] as never,
    });
    expect(screen.getByTestId('screen-checkInEdit')).toBeTruthy();
    expect(screen.getByTestId('check-in-edit-skeleton')).toBeTruthy();
    await view.release();

    expect(await screen.findByDisplayValue('Old caption')).toBeTruthy();
    // The limits are the server's: the counter and the photo count read `checkInRules`.
    expect(screen.getByText('11 / 120')).toBeTruthy();
    expect(screen.getByText('2 of 3')).toBeTruthy();
    expect(tileKeys()).toEqual(['compose-photo-saved-p1', 'compose-photo-saved-p2']);
    // Nothing to save yet.
    expect(screen.getByTestId('check-in-edit-blocked')).toHaveTextContent(
      'Change the caption or the photos to save.',
    );
  });

  it('shows the saved photos from the server with the access token', async () => {
    await openEdit();
    const image = screen.getByTestId('compose-photo-saved-p1-preview-image', {
      includeHiddenElements: true,
    });
    expect([image.props.source].flat()[0]).toEqual(
      expect.objectContaining({ uri: 'https://media.example.com/files/p1-thumb' }),
    );
  });

  it('says so when the check-in is gone', async () => {
    const view = await renderWithApi(<CheckInEditScreen />, {
      mocks: [
        {
          request: { query: CheckInDocument, variables: { id: 'c1' } },
          result: graphqlError('NOT_FOUND'),
        },
        rulesMock,
      ] as never,
    });
    await view.release();
    expect(await screen.findByTestId('check-in-edit-gone')).toBeTruthy();
    expect(screen.queryByTestId('check-in-edit-save')).toBeNull();
  });

  it('offers no form when the server does not let the viewer edit it', async () => {
    const view = await renderWithApi(<CheckInEditScreen />, {
      mocks: [loadMock({ viewerCanEdit: false }), rulesMock] as never,
    });
    await view.release();
    expect(await screen.findByTestId('check-in-edit-forbidden')).toBeTruthy();
    expect(screen.queryByTestId('check-in-edit-save')).toBeNull();
    expect(screen.queryByTestId('check-in-edit-caption')).toBeNull();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<CheckInEditScreen />, {
      mocks: [
        {
          request: { query: CheckInDocument, variables: { id: 'c1' } },
          result: graphqlError('INTERNAL_ERROR'),
        },
        loadMock(),
        rulesMock,
        rulesMock,
      ] as never,
    });
    await view.release();
    await fireEvent.press(await screen.findByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('check-in-edit-save')).toBeTruthy();
  });
});

describe('edit check-in: saving', () => {
  it('sends only the caption when only the caption changed, and the card shows it everywhere', async () => {
    const view = await openEdit([
      updateMock({ caption: 'New caption' }, { caption: 'New caption' }),
    ]);
    // The journal the viewer came from is cached.
    view.client.writeQuery({
      query: UserCheckInsDocument,
      variables: { userId: 'user-1' },
      data: {
        userCheckIns: connectionFixture([checkInFixture('c1', { photos: saved })], null),
      },
    });

    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), '  New caption ');
    await fireEvent.press(screen.getByTestId('check-in-edit-save'));
    await view.release();

    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Check-in updated')).toBeTruthy();
    const journal = view.client.readQuery({
      query: UserCheckInsDocument,
      variables: { userId: 'user-1' },
    });
    expect(journal?.userCheckIns.edges[0].node.caption).toBe('New caption');
    expect(journal?.userCheckIns.edges[0].node.editedAt).toBe('2026-11-29T12:00:00Z');
    expect(
      view.client.readQuery({ query: CheckInDocument, variables: { id: 'c1' } })?.checkIn.caption,
    ).toBe('New caption');
  });

  it('clears the caption with an empty string', async () => {
    const view = await openEdit([updateMock({ caption: '' }, { caption: null })]);
    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), '   ');
    await fireEvent.press(screen.getByTestId('check-in-edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
  });

  it('removes a photo and adds a new one, and sends the complete ordered media ids', async () => {
    const imageService = imageServiceFor([image('new')]);
    const authFetch = jest.fn().mockResolvedValueOnce(uploaded('media-new'));
    const view = await openEdit(
      [
        updateMock(
          { mediaIds: ['p2', 'media-new'] },
          { photos: [photo('p2'), photo('media-new')] },
        ),
      ],
      { imageService, rest: { authFetch } },
    );

    await fireEvent.press(screen.getByTestId('compose-photo-remove-saved-p1'));
    expect(tileKeys()).toEqual(['compose-photo-saved-p2']);
    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(tileKeys()).toHaveLength(2));
    // The picker was asked for what is left under the server's limit.
    expect(imageService.pickFromLibrary).toHaveBeenLastCalledWith({
      maxCount: 2,
      maxBytes: 2_000_000,
    });
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(screen.getByTestId('check-in-edit-save')).toBeEnabled());

    await fireEvent.press(screen.getByTestId('check-in-edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
  });

  it('keeps the order when a photo is replaced in place', async () => {
    const imageService = imageServiceFor([image('swap')]);
    const authFetch = jest.fn().mockResolvedValueOnce(uploaded('media-swap'));
    const view = await openEdit(
      [
        updateMock(
          { mediaIds: ['media-swap', 'p2'] },
          { photos: [photo('media-swap'), photo('p2')] },
        ),
      ],
      { imageService, rest: { authFetch } },
    );

    await fireEvent.press(screen.getByTestId('compose-photo-saved-p1'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Replace from library' }));
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(1));
    await waitFor(() => expect(screen.getByTestId('check-in-edit-save')).toBeEnabled());
    expect(tileKeys()[1]).toBe('compose-photo-saved-p2');

    await fireEvent.press(screen.getByTestId('check-in-edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
  });

  it('removes every photo with an empty list', async () => {
    const view = await openEdit([updateMock({ mediaIds: [] }, { photos: [] })]);
    await fireEvent.press(screen.getByTestId('compose-photo-remove-saved-p1'));
    await fireEvent.press(screen.getByTestId('compose-photo-remove-saved-p2'));
    await fireEvent.press(screen.getByTestId('check-in-edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
  });

  it('stops adding photos at the server maximum', async () => {
    await openEdit([], {}, loadMock({ photos: [photo('p1'), photo('p2'), photo('p3')] }));
    expect(screen.getByText(/the most photos a check-in can have/)).toBeTruthy();
    expect(screen.queryByTestId('compose-add-library')).toBeNull();
  });

  it('blocks saving while a photo uploads, and when the caption is too long', async () => {
    let finish: (value: unknown) => void = () => undefined;
    const authFetch = jest.fn().mockReturnValueOnce(new Promise((resolve) => (finish = resolve)));
    const imageService = imageServiceFor([image('slow')]);
    await openEdit([], { imageService, rest: { authFetch } });

    await fireEvent.press(screen.getByTestId('compose-add-library'));
    await waitFor(() => expect(screen.getByTestId('check-in-edit-save')).toBeDisabled());
    expect(screen.getByTestId('check-in-edit-blocked')).toHaveTextContent(
      'Your photos are still uploading.',
    );
    finish(uploaded('media-slow'));
    await waitFor(() => expect(screen.getByTestId('check-in-edit-save')).toBeEnabled());

    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), 'x'.repeat(121));
    expect(screen.getByTestId('check-in-edit-save')).toBeDisabled();
    expect(screen.getByTestId('check-in-edit-blocked')).toHaveTextContent(
      'The caption is too long.',
    );
  });
});

describe('edit check-in: failures', () => {
  const change = async () => {
    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), 'Changed');
    await fireEvent.press(screen.getByTestId('check-in-edit-save'));
  };

  it('explains a validation failure and clears it when the form changes', async () => {
    const view = await openEdit([
      updateMock({ caption: 'Changed' }, {}, { result: graphqlError('VALIDATION_FAILED') }),
    ]);
    await change();
    await view.release();
    const notice = await screen.findByTestId('check-in-edit-problem');
    expect(within(notice).getByText('Some changes cannot be saved')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
    expect(screen.getByDisplayValue('Changed')).toBeTruthy();

    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), 'Changed again');
    expect(screen.queryByTestId('check-in-edit-problem')).toBeNull();
  });

  it('explains FORBIDDEN', async () => {
    const view = await openEdit([
      updateMock({ caption: 'Changed' }, {}, { result: graphqlError('FORBIDDEN') }),
    ]);
    await change();
    await view.release();
    const notice = await screen.findByTestId('check-in-edit-problem');
    expect(within(notice).getByText('You cannot edit this check-in')).toBeTruthy();
  });

  it('switches to the "not available" state on NOT_FOUND', async () => {
    const view = await openEdit([
      updateMock({ caption: 'Changed' }, {}, { result: graphqlError('NOT_FOUND') }),
    ]);
    await change();
    await view.release();
    expect(await screen.findByTestId('check-in-edit-gone')).toBeTruthy();
    expect(screen.queryByTestId('check-in-edit-save')).toBeNull();
  });

  it('keeps the changes on a lost connection and saves on retry', async () => {
    const view = await openEdit([
      updateMock({ caption: 'Changed' }, {}, { error: new TypeError('Network request failed') }),
      updateMock({ caption: 'Changed' }, { caption: 'Changed' }),
    ]);
    await change();
    await view.release();
    const notice = await screen.findByTestId('check-in-edit-problem');
    expect(within(notice).getByText('No connection')).toBeTruthy();
    expect(screen.getByDisplayValue('Changed')).toBeTruthy();

    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
  });
});

describe('edit check-in: unsaved changes', () => {
  /** The user tries to leave: when the screen holds the navigation, it reports it back. */
  const leave = () => {
    if (mockGuard.prevent)
      mockGuard.callback?.({ data: { action: { type: 'GO_BACK' } }, repeat: mockRepeat });
    return { held: mockGuard.prevent };
  };

  it('lets the user leave when nothing changed', async () => {
    await openEdit();
    expect(leave().held).toBe(false);
    expect(mockRepeat).not.toHaveBeenCalled();
  });

  it('asks before discarding changes, and discards on request', async () => {
    await openEdit();
    await fireEvent.changeText(screen.getByTestId('check-in-edit-caption'), 'Something new');
    expect(leave().held).toBe(true);
    expect(await screen.findByText('Discard your changes?')).toBeTruthy();

    await fireEvent.press(screen.getByRole('button', { name: 'Keep editing' }));
    expect(mockRepeat).not.toHaveBeenCalled();
    expect(screen.getByDisplayValue('Something new')).toBeTruthy();

    leave();
    await fireEvent.press(await screen.findByRole('button', { name: 'Discard' }));
    expect(mockRepeat).toHaveBeenCalledTimes(1);
  });

  it('asks about a removed photo too', async () => {
    await openEdit();
    await fireEvent.press(screen.getByTestId('compose-photo-remove-saved-p1'));
    expect(leave().held).toBe(true);
  });
});

describe('edit check-in: offline', () => {
  it('says the device is offline, with a retry, when the check-in cannot be loaded', async () => {
    const view = await renderWithApi(<CheckInEditScreen />, {
      mocks: [] as never,
      offline: true,
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });
});

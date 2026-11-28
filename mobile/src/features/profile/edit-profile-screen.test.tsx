import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { GraphQLError } from 'graphql';
import { router } from 'expo-router';

import { AppError } from '@/lib/api';
import type { ImageService, PickResult, PreparedImage } from '@/lib/media';
import { routes } from '@/lib/routes';

import { buildProfileInput, EditProfileScreen } from './edit-profile-screen';
import {
  OwnProfileDocument,
  SetSocialLinksDocument,
  UpdateProfileDocument,
} from './profile-operations';
import {
  ownProfileData,
  photo,
  profilePayload,
  province,
  renderWithApi,
  type ProfileFixture,
} from './test-utils';

const mockListeners: ((event: {
  preventDefault: () => void;
  data: { action: unknown };
}) => void)[] = [];
const mockDispatch = jest.fn();

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useNavigation: () => ({
    addListener: (_type: string, listener: (typeof mockListeners)[number]) => {
      mockListeners.push(listener);
      return () => undefined;
    },
    dispatch: mockDispatch,
  }),
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockListeners.length = 0;
});

const load = (overrides: Partial<ProfileFixture> = {}) => ({
  request: { query: OwnProfileDocument },
  result: { data: ownProfileData(overrides) },
});

const update = (input: Record<string, unknown>, overrides: Partial<ProfileFixture> = {}) => ({
  request: { query: UpdateProfileDocument, variables: { input } },
  result: { data: { updateProfile: profilePayload(overrides) } },
});

async function openForm(
  extraMocks: object[] = [],
  options: Parameters<typeof renderWithApi>[1] extends infer O ? Partial<O> : never = {},
  overrides: Partial<ProfileFixture> = {},
) {
  const view = await renderWithApi(<EditProfileScreen />, {
    mocks: [load(overrides), ...extraMocks] as never,
    ...options,
  });
  await view.release();
  await screen.findByTestId('edit-save');
  return view;
}

describe('edit profile: states', () => {
  it('shows the skeleton while loading, then the filled form', async () => {
    const view = await renderWithApi(<EditProfileScreen />, { mocks: [load()] });
    expect(screen.getByTestId('edit-profile-skeleton')).toBeTruthy();
    expect(screen.getByTestId('screen-editProfile')).toBeTruthy();
    await view.release();

    expect(await screen.findByDisplayValue('Ada')).toBeTruthy();
    expect(screen.getByDisplayValue('Lovelace')).toBeTruthy();
    expect(screen.getByDisplayValue('ada')).toBeTruthy();
    expect(screen.getByDisplayValue('Collecting cities.')).toBeTruthy();
    expect(screen.getByText('18 / 160')).toBeTruthy();
    expect(screen.queryByTestId('edit-profile-skeleton')).toBeNull();
    // Nothing changed yet: nothing to save.
    expect(screen.getByTestId('edit-save')).toBeDisabled();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<EditProfileScreen />, {
      mocks: [
        { request: { query: OwnProfileDocument }, error: new TypeError('Network request failed') },
        load(),
      ],
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByDisplayValue('Ada')).toBeTruthy();
  });

  it('shows the hometown and opens the picker', async () => {
    await openForm([], {}, { hometown: province('06', 'Ankara') });
    expect(screen.getByText('Ankara')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('edit-hometown'));
    expect(router.push).toHaveBeenCalledWith(routes.hometown);
  });
});

describe('edit profile: saving', () => {
  it('saves only the changed fields, then closes with a confirmation', async () => {
    const view = await openForm([update({ firstName: 'Grace' }, { firstName: 'Grace' })]);
    await fireEvent.changeText(screen.getByLabelText('First name'), 'Grace');
    expect(screen.getByTestId('edit-save')).toBeEnabled();

    await fireEvent.press(screen.getByTestId('edit-save'));
    // The request is held: the button shows its busy state and a second press is ignored.
    await waitFor(() => expect(screen.getByTestId('edit-save')).toBeBusy());
    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();

    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Profile saved')).toBeTruthy();
  });

  it('puts a taken username on its field and keeps the draft', async () => {
    const view = await openForm([
      {
        request: { query: UpdateProfileDocument, variables: { input: { username: 'grace' } } },
        result: {
          errors: [new GraphQLError('taken', { extensions: { code: 'USERNAME_TAKEN' } })],
        },
      },
    ]);
    await fireEvent.changeText(screen.getByLabelText('Username'), 'grace');
    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();

    expect(
      await screen.findByText('This username is already taken. Try another one.'),
    ).toBeTruthy();
    expect(screen.getByDisplayValue('grace')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
    // The form is usable again.
    await waitFor(() => expect(screen.getByTestId('edit-save')).toBeEnabled());
  });

  it('shows other server failures in a banner without losing the draft', async () => {
    const view = await openForm([
      {
        request: { query: UpdateProfileDocument, variables: { input: { bio: 'New bio' } } },
        result: { errors: [new GraphQLError('x', { extensions: { code: 'INTERNAL_ERROR' } })] },
      },
    ]);
    await fireEvent.changeText(screen.getByLabelText('Bio'), 'New bio');
    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();
    expect(await screen.findByTestId('form-error')).toBeTruthy();
    expect(screen.getByDisplayValue('New bio')).toBeTruthy();
  });

  it('clears the bio with an empty string', () => {
    const user = { ...ownProfileData().me.profile, bio: 'Hello' };
    expect(
      buildProfileInput(
        { firstName: 'Ada', lastName: 'Lovelace', username: 'ADA', bio: '  ' },
        user,
        { avatar: null, cover: null },
      ),
    ).toEqual({ bio: '' });
  });
});

describe('edit profile: social links', () => {
  it('rejects a link that is not https and does not send it', async () => {
    await openForm();
    await fireEvent.changeText(screen.getByLabelText('Instagram'), 'http://instagram.com/ada');
    await fireEvent.press(screen.getByTestId('edit-save'));

    expect(await screen.findByText('Use a link that starts with https://.')).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
  });

  it('rejects text that is not a web address', async () => {
    await openForm();
    await fireEvent.changeText(screen.getByLabelText('Website'), 'not a link');
    await fireEvent.press(screen.getByTestId('edit-save'));
    expect(
      await screen.findByText('Enter a valid web address, for example https://example.com/you.'),
    ).toBeTruthy();
  });

  it('saves a valid link with setSocialLinks', async () => {
    const view = await openForm([
      {
        request: {
          query: SetSocialLinksDocument,
          variables: {
            input: { links: [{ platform: 'INSTAGRAM', url: 'https://instagram.com/ada' }] },
          },
        },
        result: {
          data: {
            setSocialLinks: profilePayload({
              socialLinks: [
                {
                  __typename: 'SocialLink',
                  platform: 'INSTAGRAM',
                  url: 'https://instagram.com/ada',
                },
              ],
            }),
          },
        },
      },
    ]);
    await fireEvent.changeText(screen.getByLabelText('Instagram'), ' https://instagram.com/ada ');
    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalled());
  });

  it('removes a link by emptying its field', async () => {
    const view = await openForm(
      [
        {
          request: { query: SetSocialLinksDocument, variables: { input: { links: [] } } },
          result: { data: { setSocialLinks: profilePayload() } },
        },
      ],
      {},
      {
        socialLinks: [{ __typename: 'SocialLink', platform: 'X', url: 'https://x.com/ada' }],
      },
    );
    expect(screen.getByDisplayValue('https://x.com/ada')).toBeTruthy();
    await fireEvent.changeText(screen.getByLabelText('X'), '');
    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalled());
  });
});

const prepared: PreparedImage = {
  uri: 'file:///tmp/photo.jpg',
  width: 1080,
  height: 1080,
  bytes: 200_000,
  mimeType: 'image/jpeg',
};

function imageServiceReturning(result: PickResult): ImageService {
  return {
    pickFromLibrary: jest.fn(() => Promise.resolve(result)),
    capture: jest.fn(() => Promise.resolve(result)),
    prepare: jest.fn(() => Promise.resolve([prepared])),
  };
}

const picked: PickResult = { kind: 'images', images: [prepared], rejected: [] };

const uploadedBody = (id: string) => ({
  id,
  url: `https://media.example.com/files/${id}`,
  thumbnailUrl: `https://media.example.com/files/${id}-thumb`,
  width: 1080,
  height: 1080,
});

const okResponse = (body: unknown) =>
  ({ ok: true, status: 201, json: () => Promise.resolve(body) }) as unknown as Response;
const failedResponse = (status: number, body: unknown) =>
  ({
    ok: false,
    status,
    text: () => Promise.resolve(JSON.stringify(body)),
  }) as unknown as Response;

async function chooseFromLibrary(button: 'edit-avatar-change' | 'edit-cover-change') {
  await fireEvent.press(screen.getByTestId(button));
  await fireEvent.press(await screen.findByRole('button', { name: 'Choose from library' }));
}

describe('edit profile: photos', () => {
  it('uploads a picked avatar as the single multipart part and saves its id', async () => {
    const authFetch = jest.fn(() => Promise.resolve(okResponse(uploadedBody('m1'))));
    const imageService = imageServiceReturning(picked);
    const view = await openForm([update({ avatarMediaId: 'm1' }, { avatar: photo('m1') })], {
      imageService,
      rest: { authFetch },
    });

    await chooseFromLibrary('edit-avatar-change');

    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(1));
    const [url, init] = authFetch.mock.calls[0] as unknown as [string, RequestInit];
    expect(url).toBe('https://api.example.com/api/media');
    expect(init.method).toBe('POST');
    expect(init.body).toBeInstanceOf(FormData);
    expect(imageService.pickFromLibrary).toHaveBeenCalledWith({ maxCount: 1 });

    // The uploaded photo is previewed with the URL exactly as returned.
    await waitFor(() =>
      expect([screen.getByTestId('edit-avatar-image').props.source].flat()[0]).toEqual(
        expect.objectContaining({ uri: 'https://media.example.com/files/m1' }),
      ),
    );

    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalled());
  });

  it('shows a busy state while the photo uploads and blocks saving', async () => {
    let finish: (response: Response) => void = () => undefined;
    const authFetch = jest.fn(
      () =>
        new Promise<Response>((resolve) => {
          finish = resolve;
        }),
    );
    await openForm([], { imageService: imageServiceReturning(picked), rest: { authFetch } });

    await chooseFromLibrary('edit-cover-change');
    await waitFor(() => expect(authFetch).toHaveBeenCalled());
    expect(screen.getAllByLabelText('Uploading photo').length).toBeGreaterThan(0);
    expect(screen.getByTestId('edit-save')).toBeDisabled();
    expect(screen.getByTestId('edit-cover-change')).toBeDisabled();

    finish(okResponse(uploadedBody('c9')));
    await waitFor(() => expect(screen.queryAllByLabelText('Uploading photo')).toHaveLength(0));
    expect(screen.getByTestId('edit-save')).toBeEnabled();
  });

  it.each([
    [
      'MEDIA_INVALID',
      400,
      { code: 'MEDIA_INVALID' },
      'This photo cannot be used. Choose a different image.',
    ],
    [
      'MEDIA_TOO_LARGE',
      413,
      { code: 'MEDIA_TOO_LARGE', maxBytes: 5 * 1024 * 1024 },
      'This photo is too large. Photos can be up to 5.0 MB.',
    ],
    [
      'RATE_LIMITED',
      429,
      { code: 'RATE_LIMITED', retryAfterSeconds: 30 },
      'You are doing that too often. Try again in 30 seconds.',
    ],
  ])('explains %s from the server', async (_code, status, body, expected) => {
    const authFetch = jest.fn(() => Promise.resolve(failedResponse(status, body)));
    await openForm([], { imageService: imageServiceReturning(picked), rest: { authFetch } });

    await chooseFromLibrary('edit-avatar-change');

    expect(await screen.findByText(expected)).toBeTruthy();
    // The profile still shows what the server has: nothing to save.
    expect(screen.getByTestId('edit-save')).toBeDisabled();
  });

  it('retries the same photo after a network error', async () => {
    const authFetch = jest
      .fn()
      .mockRejectedValueOnce(new TypeError('Network request failed'))
      .mockResolvedValueOnce(okResponse(uploadedBody('m2')));
    await openForm([], { imageService: imageServiceReturning(picked), rest: { authFetch } });

    await chooseFromLibrary('edit-avatar-change');
    expect(
      await screen.findByText(
        'Could not reach the server. Check your internet connection and try again.',
      ),
    ).toBeTruthy();

    await fireEvent.press(screen.getByTestId('photo-retry'));
    await waitFor(() => expect(authFetch).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(screen.queryByTestId('photo-error')).toBeNull());
    expect(screen.getByTestId('edit-save')).toBeEnabled();
  });

  it('reports a photo the image service could not prepare', async () => {
    const imageService = imageServiceReturning({
      kind: 'images',
      images: [],
      rejected: [new AppError('MEDIA_TOO_LARGE', { maxBytes: 1024 * 1024 })],
    });
    await openForm([], { imageService });
    await chooseFromLibrary('edit-avatar-change');
    expect(
      await screen.findByText('This photo is too large. Photos can be up to 1.0 MB.'),
    ).toBeTruthy();
  });

  it('asks for camera access with a rationale when it is missing', async () => {
    const imageService = imageServiceReturning({ kind: 'permission', state: 'denied' });
    await openForm([], { imageService });
    await fireEvent.press(screen.getByTestId('edit-avatar-change'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Take a photo' }));
    expect(await screen.findByTestId('photo-permission')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy();
  });

  it('removes the avatar with the explicit clear flag', async () => {
    const view = await openForm(
      [update({ clearAvatar: true }, { avatar: null })],
      { imageService: imageServiceReturning(picked) },
      { avatar: photo('old') },
    );
    await fireEvent.press(screen.getByTestId('edit-avatar-change'));
    await fireEvent.press(await screen.findByRole('button', { name: 'Remove profile photo' }));
    await fireEvent.press(screen.getByTestId('edit-save'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalled());
  });
});

describe('edit profile: unsaved changes', () => {
  it('lets the user leave when nothing changed', async () => {
    await openForm();
    const event = { preventDefault: jest.fn(), data: { action: { type: 'GO_BACK' } } };
    mockListeners.forEach((listener) => listener(event));
    expect(event.preventDefault).not.toHaveBeenCalled();
  });

  it('asks before discarding edits, and discards on request', async () => {
    await openForm();
    await fireEvent.changeText(screen.getByLabelText('Bio'), 'Something new');
    const action = { type: 'GO_BACK' };
    const event = { preventDefault: jest.fn(), data: { action } };
    mockListeners.at(-1)?.(event);

    expect(event.preventDefault).toHaveBeenCalled();
    expect(await screen.findByText('Discard your changes?')).toBeTruthy();

    await fireEvent.press(screen.getByRole('button', { name: 'Keep editing' }));
    expect(mockDispatch).not.toHaveBeenCalled();
    expect(screen.getByDisplayValue('Something new')).toBeTruthy();

    mockListeners.at(-1)?.(event);
    await fireEvent.press(await screen.findByRole('button', { name: 'Discard' }));
    expect(mockDispatch).toHaveBeenCalledWith(action);
  });
});

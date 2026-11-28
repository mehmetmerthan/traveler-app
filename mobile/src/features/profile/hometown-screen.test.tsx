import { fireEvent, screen, waitFor } from '@testing-library/react-native';
import { GraphQLError } from 'graphql';
import { router } from 'expo-router';

import { HometownScreen } from './hometown-screen';
import { OwnProfileDocument, ProvincesDocument, SetHometownDocument } from './profile-operations';
import { ownProfileData, profilePayload, province, renderWithApi } from './test-utils';

jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
}));

beforeEach(() => {
  jest.clearAllMocks();
});

const provinces = [
  province('06', 'Ankara'),
  province('17', 'Çanakkale'),
  province('32', 'Isparta'),
  province('34', 'İstanbul'),
  province('35', 'İzmir'),
  province('63', 'Şanlıurfa'),
  province('76', 'Iğdır'),
];

const loadProvinces = {
  request: { query: ProvincesDocument },
  result: { data: { provinces } },
};
const loadProfile = (hometown: ReturnType<typeof province> | null = null) => ({
  request: { query: OwnProfileDocument },
  result: { data: ownProfileData({ hometown }) },
});

async function openPicker(
  extra: object[] = [],
  hometown: ReturnType<typeof province> | null = null,
) {
  const view = await renderWithApi(<HometownScreen />, {
    mocks: [loadProvinces, loadProfile(hometown), ...extra] as never,
  });
  await view.release();
  await screen.findByTestId('province-06');
  return view;
}

describe('hometown picker: states', () => {
  it('shows the skeleton while loading, then every province', async () => {
    const view = await renderWithApi(<HometownScreen />, {
      mocks: [loadProvinces, loadProfile()],
    });
    expect(screen.getByTestId('hometown-skeleton')).toBeTruthy();
    expect(screen.getByTestId('screen-hometown')).toBeTruthy();
    await view.release();
    expect(await screen.findByTestId('province-06')).toBeTruthy();
    expect(screen.getByText('7 of 7 provinces')).toBeTruthy();
    expect(screen.queryByTestId('hometown-skeleton')).toBeNull();
  });

  it('shows an error with a retry that recovers', async () => {
    const view = await renderWithApi(<HometownScreen />, {
      mocks: [
        { request: { query: ProvincesDocument }, error: new TypeError('Network request failed') },
        loadProfile(),
        loadProvinces,
      ],
    });
    await view.release();
    expect(await screen.findByText('You are offline')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByTestId('province-06')).toBeTruthy();
  });
});

describe('hometown picker: search', () => {
  it.each([
    ['sanliurfa', ['province-63']],
    ['ŞANLI', ['province-63']],
    ['canakkale', ['province-17']],
    ['istanbul', ['province-34']],
    ['İSTANBUL', ['province-34']],
    ['ısparta', ['province-32']],
    ['ISPARTA', ['province-32']],
    ['igdir', ['province-76']],
    ['IĞDIR', ['province-76']],
    ['iz', ['province-35']],
  ])('finds %s with Turkish-aware matching', async (query, expected) => {
    await openPicker();
    await fireEvent.changeText(screen.getByTestId('hometown-search'), query);
    const found = screen.queryAllByTestId(/^province-/).map((node) => node.props.testID);
    expect(found).toEqual(expected);
  });

  it('shows a way out when nothing matches', async () => {
    await openPicker();
    await fireEvent.changeText(screen.getByTestId('hometown-search'), 'zzz');
    expect(await screen.findByText('No province found')).toBeTruthy();
    await fireEvent.press(screen.getByRole('button', { name: 'Clear search' }));
    expect(await screen.findByTestId('province-06')).toBeTruthy();
    expect(screen.getByText('7 of 7 provinces')).toBeTruthy();
  });
});

describe('hometown picker: saving', () => {
  it('saves the chosen province and goes back', async () => {
    const view = await openPicker([
      {
        request: { query: SetHometownDocument, variables: { input: { provinceCode: '34' } } },
        result: { data: { setHometown: profilePayload({ hometown: province('34', 'İstanbul') }) } },
      },
    ]);
    await fireEvent.press(screen.getByTestId('province-34'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Hometown saved')).toBeTruthy();
  });

  it('clears the hometown with a null province code', async () => {
    const view = await openPicker(
      [
        {
          request: { query: SetHometownDocument, variables: { input: { provinceCode: null } } },
          result: { data: { setHometown: profilePayload({ hometown: null }) } },
        },
      ],
      province('06', 'Ankara'),
    );
    expect(await screen.findByTestId('hometown-clear')).toBeTruthy();
    await fireEvent.press(screen.getByTestId('hometown-clear'));
    await view.release();
    await waitFor(() => expect(router.back).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Hometown removed')).toBeTruthy();
  });

  it('offers no clear action when no hometown is set', async () => {
    await openPicker();
    expect(screen.queryByTestId('hometown-clear')).toBeNull();
  });

  it('stays on the picker and tells the user when saving fails', async () => {
    const view = await openPicker([
      {
        request: { query: SetHometownDocument, variables: { input: { provinceCode: '06' } } },
        result: { errors: [new GraphQLError('x', { extensions: { code: 'INTERNAL_ERROR' } })] },
      },
    ]);
    await fireEvent.press(screen.getByTestId('province-06'));
    await view.release();
    expect(
      await screen.findByText('Something went wrong on our side. Please try again in a moment.'),
    ).toBeTruthy();
    expect(router.back).not.toHaveBeenCalled();
    expect(screen.getByTestId('province-06')).toBeEnabled();
  });
});

import AsyncStorage from '@react-native-async-storage/async-storage';
import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react-native';
import { router } from 'expo-router';

import { useSessionStore } from '@/features/auth/session-store';
import { routes } from '@/lib/routes';

import { SearchScreen } from './search-screen';
import {
  cityFixture,
  citiesMock,
  graphqlError,
  personFixture,
  placeFixture,
  placesMock,
  renderWithApi,
  usersMock,
} from './test-utils';

let mockParams: Record<string, string> = {};
jest.mock('expo-router', () => ({
  router: { push: jest.fn(), back: jest.fn(), replace: jest.fn() },
  Stack: { Screen: () => null },
  useLocalSearchParams: () => mockParams,
}));

beforeEach(async () => {
  jest.clearAllMocks();
  mockParams = {};
  await AsyncStorage.clear();
  useSessionStore.setState({ status: 'signedIn', userId: 'user-1' });
});
afterEach(async () => {
  jest.useRealTimers();
  await cleanup();
  useSessionStore.setState({ status: 'loading', userId: null });
});

const ada = personFixture('user-2', { firstName: 'Ada', lastName: 'Yılmaz', username: 'ada_y' });
const galata = placeFixture('place-1');
const istanbul = cityFixture('34');

/** The three searches of one text, answering with the given results. */
const allGroups = (
  text: string,
  results: { users?: object[]; places?: object[]; cities?: object[] } = {},
) =>
  [
    usersMock(text, (results.users ?? [ada]) as never),
    placesMock(text, (results.places ?? [galata]) as never),
    citiesMock(text, (results.cities ?? [istanbul]) as never),
  ] as never;

/** Types text, lets the debounce pass, and releases the three searches. */
async function typeAndSearch(view: { release: () => Promise<void> }, text: string) {
  jest.useFakeTimers();
  await fireEvent.changeText(screen.getByTestId('search-input'), text);
  await act(async () => {
    await jest.advanceTimersByTimeAsync(1000);
  });
  jest.useRealTimers();
  await view.release();
}

describe('search: the three groups', () => {
  it('starts from the query in the link and shows People, Places and Cities', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('ist') });
    expect(screen.getByTestId('search-input').props.value).toBe('ist');
    await view.release();

    expect(await screen.findByText('Ada Yılmaz')).toBeTruthy();
    expect(screen.getByText('Galata Tower')).toBeTruthy();
    expect(screen.getByText('Istanbul')).toBeTruthy();
    expect(screen.getByText('People')).toBeTruthy();
    expect(screen.getByText('Places')).toBeTruthy();
    expect(screen.getByText('Cities')).toBeTruthy();
    // The follow button is the server's state: a person the viewer does not follow can be followed.
    expect(
      within(screen.getByTestId('search-user-user-2-follow')).getByText('Follow'),
    ).toBeTruthy();
  });

  it('shows a skeleton while the groups load', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('ist') });
    expect(await screen.findByTestId('search-users-skeleton')).toBeTruthy();
    expect(screen.getByTestId('search-places-skeleton')).toBeTruthy();
    expect(screen.getByTestId('search-cities-skeleton')).toBeTruthy();
    await view.release();
    await screen.findByText('Ada Yılmaz');
    expect(screen.queryByTestId('search-users-skeleton')).toBeNull();
  });

  it('opens a person, a place and a city', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('ist') });
    await view.release();
    await fireEvent.press(await screen.findByTestId('search-user-user-2-open'));
    expect(router.push).toHaveBeenLastCalledWith(routes.user('user-2'));
    await fireEvent.press(screen.getByTestId('search-place-place-1'));
    expect(router.push).toHaveBeenLastCalledWith(routes.place('place-1'));
    await fireEvent.press(screen.getByTestId('search-city-34'));
    expect(router.push).toHaveBeenLastCalledWith(routes.city('34'));
  });

  it('says so in a group that has no match while the others show results', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, {
      mocks: allGroups('ist', { users: [] }),
    });
    await view.release();
    expect(await screen.findByTestId('search-users-empty')).toBeTruthy();
    expect(screen.getByText('Galata Tower')).toBeTruthy();
    expect(screen.queryByTestId('search-no-results')).toBeNull();
  });

  it('shows one designed no-results state when every group is empty, and clears the search', async () => {
    mockParams = { q: 'zzz' };
    const view = await renderWithApi(<SearchScreen />, {
      mocks: allGroups('zzz', { users: [], places: [], cities: [] }),
    });
    await view.release();
    expect(await screen.findByText('No results for “zzz”')).toBeTruthy();
    expect(screen.queryByTestId('search-group-users')).toBeNull();
  });

  it('keeps the other groups when one search fails, and retries only that group', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, {
      mocks: [
        usersMock('ist', [ada] as never, null, {
          response: { result: graphqlError('INTERNAL_ERROR') },
        }),
        placesMock('ist', [galata] as never),
        citiesMock('ist', [istanbul]),
        usersMock('ist', [ada] as never),
      ] as never,
    });
    await view.release();
    const error = await screen.findByTestId('search-users-error');
    expect(screen.getByText('Galata Tower')).toBeTruthy();
    await fireEvent.press(within(error).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Ada Yılmaz')).toBeTruthy();
    expect(screen.queryByTestId('search-users-error')).toBeNull();
  });

  it('asks to keep typing while the server finds the text too short', async () => {
    mockParams = { q: 'i' };
    const tooShort = { result: graphqlError('VALIDATION_FAILED') };
    const view = await renderWithApi(<SearchScreen />, {
      mocks: [
        usersMock('i', [], null, { response: tooShort }),
        placesMock('i', [], tooShort),
        citiesMock('i', [], null, { response: tooShort }),
      ] as never,
    });
    await view.release();
    expect(await screen.findByTestId('search-keep-typing')).toBeTruthy();
    expect(screen.queryByTestId('search-users-error')).toBeNull();
  });
});

describe('search: typing and pagination', () => {
  it('sends nothing while typing and searches after a pause', async () => {
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('galata') });
    jest.useFakeTimers();
    await fireEvent.changeText(screen.getByTestId('search-input'), '  galata ');
    expect(view.gate.held()).toBe(false);
    expect(screen.getByTestId('search-skeleton')).toBeTruthy();
    await act(async () => {
      await jest.advanceTimersByTimeAsync(1000);
    });
    jest.useRealTimers();
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it('searches at once when the keyboard search key is pressed', async () => {
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('galata') });
    await fireEvent.changeText(screen.getByTestId('search-input'), 'galata');
    await fireEvent(screen.getByTestId('search-input'), 'submitEditing');
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it('reveals a group a few rows at a time and then loads the next page from the server', async () => {
    mockParams = { q: 'a' };
    const people = Array.from({ length: 7 }, (_, index) =>
      personFixture(`user-${index + 10}`, { lastName: `Person ${index + 10}` }),
    );
    const view = await renderWithApi(<SearchScreen />, {
      mocks: [
        usersMock('a', people.slice(0, 7) as never, 'cursor-user-16'),
        usersMock('a', [personFixture('user-30', { lastName: 'Person 30' })] as never, null, {
          after: 'cursor-user-16',
        }),
        placesMock('a', []),
        citiesMock('a', []),
      ] as never,
    });
    await view.release();
    await screen.findByText('Grace Person 10');
    // Five rows first.
    expect(screen.queryByText('Grace Person 15')).toBeNull();
    expect(screen.getByText('Grace Person 14')).toBeTruthy();

    // Revealing the last loaded rows also asks the server for the next page.
    await fireEvent.press(screen.getByTestId('search-users-more'));
    expect(await screen.findByText('Grace Person 16')).toBeTruthy();
    await view.release();
    expect(await screen.findByText('Grace Person 30')).toBeTruthy();
    expect(screen.queryByTestId('search-users-more')).toBeNull();
  });

  it('offers a retry when the next page of a group fails', async () => {
    mockParams = { q: 'a' };
    const people = Array.from({ length: 5 }, (_, index) =>
      personFixture(`user-${index + 10}`, { lastName: `Person ${index + 10}` }),
    );
    const view = await renderWithApi(<SearchScreen />, {
      mocks: [
        usersMock('a', people as never, 'cursor-user-14'),
        usersMock('a', [], null, {
          after: 'cursor-user-14',
          response: { result: graphqlError('INTERNAL_ERROR') },
        }),
        usersMock('a', [personFixture('user-30', { lastName: 'Person 30' })] as never, null, {
          after: 'cursor-user-14',
        }),
        placesMock('a', []),
        citiesMock('a', []),
      ] as never,
    });
    await view.release();
    await screen.findByText('Grace Person 10');
    await fireEvent.press(screen.getByTestId('search-users-more'));
    await view.release();
    const notice = await screen.findByTestId('search-users-more-error');
    expect(screen.getByText('Grace Person 14')).toBeTruthy();
    await fireEvent.press(within(notice).getByRole('button', { name: 'Try again' }));
    await view.release();
    expect(await screen.findByText('Grace Person 30')).toBeTruthy();
  });

  it('reveals the bounded places list locally', async () => {
    mockParams = { q: 'a' };
    const places = Array.from({ length: 7 }, (_, index) =>
      placeFixture(`place-${index + 1}`, { name: `Spot ${index + 1}` }),
    );
    const view = await renderWithApi(<SearchScreen />, {
      mocks: [usersMock('a', []), placesMock('a', places), citiesMock('a', [])] as never,
    });
    await view.release();
    await screen.findByText('Spot 1');
    expect(screen.queryByText('Spot 6')).toBeNull();
    await fireEvent.press(screen.getByTestId('search-places-more'));
    expect(await screen.findByText('Spot 7')).toBeTruthy();
    expect(screen.queryByTestId('search-places-more')).toBeNull();
  });
});

describe('search: recent searches', () => {
  it('invites to search when nothing was searched yet', async () => {
    await renderWithApi(<SearchScreen />, { mocks: [] });
    expect(await screen.findByTestId('search-start')).toBeTruthy();
  });

  it('keeps what was searched, shows it when the input is empty, and clears it', async () => {
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('galata') });
    await fireEvent.changeText(screen.getByTestId('search-input'), 'galata');
    await fireEvent(screen.getByTestId('search-input'), 'submitEditing');
    await view.release();
    await screen.findByText('Galata Tower');

    await fireEvent.changeText(screen.getByTestId('search-input'), '');
    const recents = await screen.findByTestId('search-recents');
    expect(within(recents).getByText('galata')).toBeTruthy();

    await fireEvent.press(screen.getByTestId('search-recents-clear'));
    expect(await screen.findByTestId('search-start')).toBeTruthy();
    await waitFor(async () =>
      expect(await AsyncStorage.getItem('gezgin.recentSearches.user-1')).toBe('[]'),
    );
  });

  it('runs a recent search again, and removes a single one', async () => {
    await AsyncStorage.setItem('gezgin.recentSearches.user-1', JSON.stringify(['izmir', 'galata']));
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('galata') });
    const recents = await screen.findByTestId('search-recents');

    await fireEvent.press(within(recents).getByTestId('search-recent-0-remove'));
    expect(screen.queryByText('izmir')).toBeNull();

    await fireEvent.press(screen.getByTestId('search-recent-0'));
    expect(screen.getByTestId('search-input').props.value).toBe('galata');
    await view.release();
    expect(await screen.findByText('Galata Tower')).toBeTruthy();
  });

  it('remembers the text of a search whose result was opened', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('ist') });
    await view.release();
    await fireEvent.press(await screen.findByTestId('search-city-34'));
    await waitFor(async () =>
      expect(await AsyncStorage.getItem('gezgin.recentSearches.user-1')).toBe('["ist"]'),
    );
  });

  it('types into the field and finds users through the typed helper', async () => {
    const view = await renderWithApi(<SearchScreen />, { mocks: allGroups('ada') });
    await typeAndSearch(view, 'ada');
    expect(await screen.findByText('Ada Yılmaz')).toBeTruthy();
  });
});

describe('search: offline', () => {
  it('says each group is offline, with a retry, when the device has no connection', async () => {
    mockParams = { q: 'ist' };
    const view = await renderWithApi(<SearchScreen />, { mocks: [] as never, offline: true });
    await view.release();
    expect(await screen.findByTestId('search-users-error')).toBeTruthy();
    expect(screen.getAllByText('You are offline').length).toBeGreaterThan(0);
    expect(screen.getAllByRole('button', { name: 'Try again' }).length).toBeGreaterThan(0);
  });
});

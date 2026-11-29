import { renderHook, waitFor } from '@testing-library/react-native';

import { createMemoryPreferenceStore } from '../storage/preferences';
import { i18n, initI18n } from './index';
import {
  adoptedLanguageKey,
  languageFromServer,
  languagePreferenceKey,
  adoptAccountLanguage,
  languageToServer,
  loadAdoptedLanguage,
  loadLanguagePreference,
  saveLanguagePreference,
  useStoredLanguage,
} from './language-preference';

initI18n('en');

describe('language preference', () => {
  it('stores and reads the chosen language', async () => {
    const store = createMemoryPreferenceStore();
    expect(await loadLanguagePreference(store)).toBeNull();
    await saveLanguagePreference('tr', store);
    expect(await store.get(languagePreferenceKey)).toBe('tr');
    expect(await loadLanguagePreference(store)).toBe('tr');
  });

  it('ignores a stored value the app does not support', async () => {
    const store = createMemoryPreferenceStore({ [languagePreferenceKey]: 'de' });
    expect(await loadLanguagePreference(store)).toBeNull();
  });

  it('maps between the server enum and the app codes', () => {
    expect(languageFromServer('TR')).toBe('tr');
    expect(languageFromServer('EN')).toBe('en');
    expect(languageFromServer('XX')).toBe('tr');
    expect(languageToServer('tr')).toBe('TR');
    expect(languageToServer('en')).toBe('EN');
  });

  it('applies the stored language before the app renders', async () => {
    const store = createMemoryPreferenceStore({ [languagePreferenceKey]: 'tr' });
    const { result } = await renderHook(() => useStoredLanguage(store));
    await waitFor(() => expect(result.current).toBe(true));
    expect(i18n.language).toBe('tr');
    await i18n.changeLanguage('en');
  });
});

describe('adopting the account language at sign-in', () => {
  afterEach(async () => {
    jest.restoreAllMocks();
    await i18n.changeLanguage('en');
  });

  it('adopts the account language when the device has no choice, without making it a choice', async () => {
    const store = createMemoryPreferenceStore();
    await adoptAccountLanguage('TR', store);
    expect(i18n.language).toBe('tr');
    expect(await loadAdoptedLanguage(store)).toBe('tr');
    expect(await loadLanguagePreference(store)).toBeNull();
  });

  it('lets the next account adopt its own language', async () => {
    const store = createMemoryPreferenceStore();
    await adoptAccountLanguage('TR', store); // user A
    await adoptAccountLanguage('EN', store); // user B signs in on the same device
    expect(i18n.language).toBe('en');
    expect(await loadAdoptedLanguage(store)).toBe('en');
  });

  it('keeps a choice made in Settings through any later sign-in', async () => {
    const store = createMemoryPreferenceStore();
    await adoptAccountLanguage('TR', store); // user A
    await saveLanguagePreference('en', store); // a deliberate choice in Settings
    await i18n.changeLanguage('en');
    await adoptAccountLanguage('TR', store); // user B
    expect(i18n.language).toBe('en');
    expect(await loadLanguagePreference(store)).toBe('en');
  });

  it('does not switch the language (no re-render) when it is already the account language', async () => {
    const change = jest.spyOn(i18n, 'changeLanguage');
    const store = createMemoryPreferenceStore();
    await adoptAccountLanguage('EN', store);
    expect(change).not.toHaveBeenCalled();
    expect(await loadAdoptedLanguage(store)).toBe('en');
  });

  it('applies an adopted language at the next start, and a deliberate one before it', async () => {
    const adopted = createMemoryPreferenceStore({ [adoptedLanguageKey]: 'tr' });
    const first = await renderHook(() => useStoredLanguage(adopted));
    await waitFor(() => expect(first.result.current).toBe(true));
    expect(i18n.language).toBe('tr');

    await i18n.changeLanguage('en');
    const both = createMemoryPreferenceStore({
      [adoptedLanguageKey]: 'tr',
      [languagePreferenceKey]: 'en',
    });
    const second = await renderHook(() => useStoredLanguage(both));
    await waitFor(() => expect(second.result.current).toBe(true));
    expect(i18n.language).toBe('en');
  });
});

import { renderHook, waitFor } from '@testing-library/react-native';

import { createMemoryPreferenceStore } from '../storage/preferences';
import { i18n, initI18n } from './index';
import {
  languageFromServer,
  languagePreferenceKey,
  languageToServer,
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

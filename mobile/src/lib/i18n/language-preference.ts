import { useEffect, useState } from 'react';

import { createAsyncPreferenceStore, type PreferenceStore } from '../storage/preferences';
import { i18n } from './index';
import { supportedLanguageCodes, type LanguageCode } from './languages';

export const languagePreferenceKey = 'gezgin.language';

const defaultStore = createAsyncPreferenceStore();

function isSupported(value: string | null): value is LanguageCode {
  return value !== null && (supportedLanguageCodes as string[]).includes(value);
}

/** The language the user chose in Settings on this device, or `null` when never chosen. */
export async function loadLanguagePreference(
  store: PreferenceStore = defaultStore,
): Promise<LanguageCode | null> {
  const value = await store.get(languagePreferenceKey);
  return isSupported(value) ? value : null;
}

export async function saveLanguagePreference(
  language: LanguageCode,
  store: PreferenceStore = defaultStore,
): Promise<void> {
  await store.set(languagePreferenceKey, language);
}

/** Server enum value (`TR`, `EN`) to the app's language code. */
export function languageFromServer(value: string): LanguageCode {
  const code = value.toLowerCase();
  return isSupported(code) ? code : supportedLanguageCodes[0];
}

export function languageToServer(language: LanguageCode): 'TR' | 'EN' {
  return language === 'en' ? 'EN' : 'TR';
}

/**
 * Applies the stored language choice before the app renders, so a returning user (also before
 * sign-in) never sees the device language flash. Resolves `ready` once the store answered.
 */
export function useStoredLanguage(store: PreferenceStore = defaultStore): boolean {
  const [ready, setReady] = useState(false);
  useEffect(() => {
    let active = true;
    loadLanguagePreference(store)
      .then(async (stored) => {
        if (stored && stored !== i18n.language) await i18n.changeLanguage(stored);
      })
      .catch(() => undefined)
      .finally(() => {
        if (active) setReady(true);
      });
    return () => {
      active = false;
    };
  }, [store]);
  return ready;
}

import { useEffect, useState } from 'react';

import { createAsyncPreferenceStore, type PreferenceStore } from '../storage/preferences';
import { i18n } from './index';
import { supportedLanguageCodes, type LanguageCode } from './languages';

export const languagePreferenceKey = 'gezgin.language';
/** The language an account brought to this device at sign-in; never a deliberate choice. */
export const adoptedLanguageKey = 'gezgin.language.adopted';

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

/** The language adopted from an account at sign-in on this device, or `null`. */
export async function loadAdoptedLanguage(
  store: PreferenceStore = defaultStore,
): Promise<LanguageCode | null> {
  const value = await store.get(adoptedLanguageKey);
  return isSupported(value) ? value : null;
}

/**
 * Signing in on a device that has no language choice of its own adopts the account's language
 * (chosen on another device), so the app speaks the same language everywhere. A choice made in
 * Settings on this device is stored under its own key and always wins: it is never overridden.
 * An adopted language is remembered under a separate key, so it is applied at the next start
 * and a later sign-in by another account adopts that account's language instead. Nothing is
 * switched (no re-render, no flash) when the language is already the current one.
 */
export async function adoptAccountLanguage(
  accountLanguage: string,
  store: PreferenceStore = defaultStore,
): Promise<void> {
  if ((await loadLanguagePreference(store)) !== null) return;
  const language = languageFromServer(accountLanguage);
  if (language !== i18n.language) await i18n.changeLanguage(language);
  await store.set(adoptedLanguageKey, language);
}

/**
 * Applies the stored language choice before the app renders, so a returning user (also before
 * sign-in) never sees the device language flash. Resolves `ready` once the store answered.
 */
export function useStoredLanguage(store: PreferenceStore = defaultStore): boolean {
  const [ready, setReady] = useState(false);
  useEffect(() => {
    let active = true;
    // A deliberate choice first, else the language an account brought to this device.
    loadLanguagePreference(store)
      .then(async (chosen) => chosen ?? (await loadAdoptedLanguage(store)))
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

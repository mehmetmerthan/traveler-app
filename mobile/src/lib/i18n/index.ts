import { getLocales } from 'expo-localization';
import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';

import { defaultLanguage, languages, supportedLanguageCodes, type LanguageCode } from './languages';

/** Picks the first device language we support, otherwise the default (Turkish). */
export function resolveDeviceLanguage(deviceCodes: readonly (string | null)[]): LanguageCode {
  for (const code of deviceCodes) {
    const match = supportedLanguageCodes.find((supported) => supported === code);
    if (match) return match;
  }
  return defaultLanguage;
}

/** Initializes i18next once; later calls return the same instance. */
export function initI18n(language?: LanguageCode): typeof i18n {
  if (!i18n.isInitialized) {
    // eslint-disable-next-line import/no-named-as-default-member -- i18next default instance API
    void i18n.use(initReactI18next).init({
      resources: languages,
      lng: language ?? resolveDeviceLanguage(getLocales().map((locale) => locale.languageCode)),
      fallbackLng: defaultLanguage,
      supportedLngs: supportedLanguageCodes,
      interpolation: { escapeValue: false },
      initAsync: false,
    });
  }
  return i18n;
}

export { i18n };
export type { LanguageCode };

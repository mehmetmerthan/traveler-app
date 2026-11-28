import en from '@/locales/en.json';
import tr from '@/locales/tr.json';

/**
 * Registry of supported languages. To add a language: add `src/locales/<code>.json` and one
 * line below. The first entry is the default and the fallback (Turkish).
 */
export const languages = {
  tr: { translation: tr },
  en: { translation: en },
} as const;

export type LanguageCode = keyof typeof languages;

export const supportedLanguageCodes = Object.keys(languages) as LanguageCode[];

export const defaultLanguage: LanguageCode = supportedLanguageCodes[0];

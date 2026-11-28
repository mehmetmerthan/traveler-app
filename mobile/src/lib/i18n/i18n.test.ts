import en from '@/locales/en.json';
import tr from '@/locales/tr.json';

import { resolveDeviceLanguage } from './index';
import { defaultLanguage, languages } from './languages';

function flatten(value: object, prefix = ''): string[] {
  return Object.entries(value).flatMap(([key, child]) =>
    child !== null && typeof child === 'object'
      ? flatten(child, `${prefix}${key}.`)
      : [`${prefix}${key}`],
  );
}

describe('locales', () => {
  it('have identical key sets in Turkish and English', () => {
    expect(flatten(tr).sort()).toEqual(flatten(en).sort());
  });

  it('have no empty strings', () => {
    for (const file of [tr, en]) {
      expect(JSON.stringify(file)).not.toContain('""');
    }
  });

  it('register every language file', () => {
    expect(Object.keys(languages)).toEqual(['tr', 'en']);
  });
});

describe('resolveDeviceLanguage', () => {
  it('uses the first supported device language', () => {
    expect(resolveDeviceLanguage(['de', 'en', 'tr'])).toBe('en');
  });

  it('falls back to Turkish when nothing matches', () => {
    expect(resolveDeviceLanguage(['de', null])).toBe(defaultLanguage);
    expect(defaultLanguage).toBe('tr');
  });
});

/**
 * Upper-cases one character the Turkish way: the dotted i becomes İ and the dotless ı becomes I.
 * Implemented by hand because `toLocaleUpperCase('tr')` depends on the JS engine's ICU data.
 */
export function upperTr(char: string): string {
  if (char === 'i') return 'İ';
  if (char === 'ı') return 'I';
  return char.toUpperCase();
}

const separators = /[\s._-]+/;

/**
 * Initials for an avatar fallback: the first letter of the first and the last name part
 * ("ayşe nur kaya" gives "AK"), or one letter for a single word. Turkish-aware (İ, ı).
 */
export function getInitials(name: string): string {
  const parts = name.trim().split(separators).filter(Boolean);
  if (parts.length === 0) return '';
  const first = Array.from(parts[0])[0];
  if (parts.length === 1) return upperTr(first);
  const last = Array.from(parts[parts.length - 1])[0];
  return upperTr(first) + upperTr(last);
}

const turkishFold: Record<string, string> = {
  ç: 'c',
  ğ: 'g',
  ö: 'o',
  ş: 's',
  ü: 'u',
};

/**
 * Folds text for Turkish-aware matching: the dotted and dotless capital and small i all become
 * `i`, the Turkish letters lose their marks (`ç ğ ö ş ü` become `c g o s u`) and so do accents.
 * "ISPARTA", "ısparta" and "İsparta" fold to the same text, and "sanliurfa" finds "Şanlıurfa".
 * Used for search only; never for display.
 */
export function foldForSearch(text: string): string {
  return text
    .replace(/[İIı]/g, 'i')
    .toLowerCase()
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/[çğöşü]/g, (letter) => turkishFold[letter] ?? letter)
    .trim();
}

/** True when every word of `query` appears (folded) somewhere in `text`. An empty query matches. */
export function matchesSearch(text: string, query: string): boolean {
  const words = foldForSearch(query).split(/\s+/).filter(Boolean);
  if (words.length === 0) return true;
  const haystack = foldForSearch(text);
  return words.every((word) => haystack.includes(word));
}

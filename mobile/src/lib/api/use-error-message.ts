import { useCallback } from 'react';

import { useTranslate } from '../format/use-format';
import { errorMessage } from './error-messages';

/** `const message = useErrorMessage(); message(error)` gives the localized text for a failure. */
export function useErrorMessage(): (error: unknown) => string {
  const { translate, lang } = useTranslate();
  return useCallback((error: unknown) => errorMessage(error, translate, lang), [translate, lang]);
}

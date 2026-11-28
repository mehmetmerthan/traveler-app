import { useApolloClient } from '@apollo/client/react';
import { useCallback } from 'react';
import { useTranslation } from 'react-i18next';

import { SetLanguageDocument } from '@/features/profile/profile-operations';
import { i18n as appI18n } from '@/lib/i18n';
import { languageToServer, saveLanguagePreference } from '@/lib/i18n/language-preference';
import type { LanguageCode } from '@/lib/i18n/languages';
import { useToast } from '@/ui';

/**
 * Switches the app language at once, then keeps it: the whole app re-renders in the new
 * language, the choice is stored on the device (so the next start, also before sign-in, uses
 * it) and saved on the account with `setLanguage`. Server text cached in the old language
 * (`staticPage`) is dropped. If the account cannot be updated the choice still holds on this
 * device and the user is told.
 */
export function useLanguageSwitch() {
  const { i18n } = useTranslation();
  const client = useApolloClient();
  const toast = useToast();

  return useCallback(
    async (language: LanguageCode) => {
      if (language === i18n.language) return;
      await i18n.changeLanguage(language);
      await saveLanguagePreference(language);
      client.cache.evict({ id: 'ROOT_QUERY', fieldName: 'staticPage' });
      client.cache.gc();
      try {
        await client.mutate({
          mutation: SetLanguageDocument,
          variables: { input: { language: languageToServer(language) } },
        });
      } catch {
        // Spoken in the language just chosen; `appI18n` already switched.
        toast.show({ message: appI18n.t('settings.language.syncFailed'), tone: 'info' });
      }
    },
    [i18n, client, toast],
  );
}

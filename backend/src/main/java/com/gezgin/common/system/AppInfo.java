package com.gezgin.common.system;

import com.gezgin.common.i18n.Language;
import java.time.Instant;
import java.util.List;

/** GraphQL type {@code AppInfo}. */
record AppInfo(
        String serverVersion,
        String minimumSupportedAppVersion,
        List<Language> supportedLanguages,
        Language defaultLanguage,
        Instant serverTime) {}

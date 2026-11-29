package com.gezgin.gamification;

import com.gezgin.common.i18n.Language;
import java.util.List;
import java.util.Locale;

/**
 * The server-owned sentence of a challenge: its completion condition (CHL-1, {@code ChallengeSummary.description}). The numbers,
 * hours and category names in it come from the rule of the instance, never from this class; only the wording is here, in the two
 * supported languages. Built from the rule so the text can never disagree with what is counted.
 */
final class ChallengeTexts {

    private ChallengeTexts() {}

    /**
     * The completion condition in one sentence.
     *
     * @param categoryNames the localized names of the categories of a CATEGORY_DISTINCT_PLACES rule
     */
    static String description(ChallengeRule rule, Language language, List<String> categoryNames) {
        boolean en = language == Language.EN;
        int n = rule.target();
        return switch (rule.type()) {
            case CHECKINS_IN_HOURS -> en
                    ? "Check in " + n + (n == 1 ? " time" : " times") + " between " + hour(rule.fromHour()) + " and "
                            + hour(rule.toHour()) + "."
                    : hour(rule.fromHour()) + " ile " + hour(rule.toHour()) + " arasında " + n + " kez check-in yap.";
            case PHOTO_CHECKINS -> en
                    ? "Make " + n + (n == 1 ? " check-in" : " check-ins") + " with a photo."
                    : n + " fotoğraflı check-in yap.";
            case CONSECUTIVE_DAYS -> en
                    ? "Check in on " + n + " consecutive days."
                    : "Üst üste " + n + " gün check-in yap.";
            case BADGES_EARNED -> en
                    ? "Earn " + n + (n == 1 ? " new badge." : " new badges.")
                    : n + " yeni rozet kazan.";
            case WEEKEND_CHECKINS -> en
                    ? "Check in " + n + (n == 1 ? " time" : " times") + " on a Saturday or Sunday."
                    : "Cumartesi veya pazar günleri " + n + " kez check-in yap.";
            case CATEGORY_DISTINCT_PLACES -> en
                    ? "Check in at " + n + " different places of these categories: " + String.join(", ", categoryNames) + "."
                    : String.join(", ", categoryNames) + " kategorilerinde " + n + " farklı yerde check-in yap.";
            case NEW_CITIES -> en
                    ? "Check in in " + n + (n == 1 ? " city" : " cities") + " you have never visited before."
                    : "Daha önce hiç gitmediğin " + n + " şehirde check-in yap.";
            case TOTAL_CHECKINS -> en
                    ? "Make " + n + (n == 1 ? " check-in." : " check-ins.")
                    : n + " check-in yap.";
        };
    }

    private static String hour(Integer hour) {
        return String.format(Locale.ROOT, "%02d:00", hour);
    }
}

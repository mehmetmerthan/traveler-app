package com.gezgin.gamification;

import com.gezgin.common.i18n.Language;
import java.time.Month;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.List;
import java.util.Locale;

/**
 * The server-owned sentences of badges that are built from data: the earning condition of {@code BadgeCondition.text}
 * (BDG-8) and the month shown in the name of a monthly winner badge. The numbers, hours, radii and names in them come from
 * the rule parameters and the catalog, never from this class; only the wording is here, in the two supported languages.
 */
final class BadgeTexts {

    private BadgeTexts() {}

    private static Locale locale(Language language) {
        return language == Language.EN ? Locale.ENGLISH : Locale.forLanguageTag("tr");
    }

    /** {@code "Kasım 2026"} or {@code "November 2026"} for a month {@code YYYY-MM}. */
    static String monthLabel(String month, Language language) {
        YearMonth parsed = YearMonth.parse(month);
        Month name = parsed.getMonth();
        return name.getDisplayName(TextStyle.FULL_STANDALONE, locale(language)) + " " + parsed.getYear();
    }

    /**
     * The badge name for a month: the monthly pattern with {@code {month}} replaced; without a month, or for a badge without
     * a pattern, the generic name.
     */
    static String name(BadgeDefinition badge, String month, Language language) {
        String pattern = badge.monthNamePattern(language);
        if (month == null || pattern == null) {
            return badge.name(language);
        }
        return pattern.replace("{month}", monthLabel(month, language));
    }

    /**
     * The earning condition in one sentence.
     *
     * @param provinceCount the number of provinces (the target of ALL_TR_PROVINCES)
     * @param categoryNames the localized names of the categories of a CATEGORY_DISTINCT_PLACES rule
     */
    static String condition(BadgeDefinition badge, Language language, int provinceCount, List<String> categoryNames) {
        BadgeRule rule = badge.rule();
        boolean en = language == Language.EN;
        String name = badge.name(language);
        return switch (rule.type()) {
            case LANDMARK_ZONE -> en
                    ? "Check in within " + rule.radiusMeters() + " m of " + name + "."
                    : name + " noktasına " + rule.radiusMeters() + " metre içinde check-in yap.";
            case CITY_VISIT -> en
                    ? "Make your first check-in in " + name + "."
                    : name + " şehrinde ilk check-in'ini yap.";
            case FIRST_CHECKIN -> en ? "Make your first scoring check-in." : "İlk puan getiren check-in'ini yap.";
            case DISTINCT_PLACES -> en
                    ? "Check in at " + rule.count() + " different places."
                    : rule.count() + " farklı yerde check-in yap.";
            case DISTINCT_CITIES -> en
                    ? "Check in in " + rule.count() + " different cities."
                    : rule.count() + " farklı şehirde check-in yap.";
            case DISTINCT_COUNTRIES -> en
                    ? "Check in in " + rule.count() + " different countries."
                    : rule.count() + " farklı ülkede check-in yap.";
            case ALL_TR_PROVINCES -> en
                    ? "Check in in all " + provinceCount + " provinces of Turkey."
                    : "Türkiye'nin " + provinceCount + " ilinin hepsinde check-in yap.";
            case NIGHT_CHECKINS -> en
                    ? "Make " + rule.count() + " check-ins between " + hour(rule.fromHour()) + " and "
                            + hour(rule.toHour()) + "."
                    : hour(rule.fromHour()) + " ile " + hour(rule.toHour()) + " arasında " + rule.count()
                            + " check-in yap.";
            case PHOTO_CHECKINS -> en
                    ? "Make " + rule.count() + " check-ins with a photo."
                    : rule.count() + " fotoğraflı check-in yap.";
            case CATEGORY_DISTINCT_PLACES -> en
                    ? "Check in at " + rule.count() + " different places of these categories: "
                            + String.join(", ", categoryNames) + "."
                    : String.join(", ", categoryNames) + " kategorilerinde " + rule.count()
                            + " farklı yerde check-in yap.";
            case MONTHLY_RANK -> en
                    ? "Finish a month in place " + rule.rank() + " of the monthly leaderboard."
                    : "Bir ayı aylık liderlik tablosunda " + rule.rank() + ". sırada bitir.";
        };
    }

    private static String hour(Integer hour) {
        return String.format(Locale.ROOT, "%02d:00", hour);
    }
}

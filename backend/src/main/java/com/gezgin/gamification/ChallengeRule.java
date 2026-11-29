package com.gezgin.gamification;

import com.gezgin.gamification.GamificationViews.ChallengeRuleType;
import com.gezgin.gamification.GamificationViews.ChallengeUnit;
import com.gezgin.place.PlaceCategoryCode;
import java.util.List;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The rule of a challenge as data (BR-9.1, BR-9.3): the type, the target and the parameters read from the row. Nothing about
 * thresholds, hours or categories is written in code; this record only parses and validates what the row says.
 *
 * <p>The target is its own column. {@code rule_params} holds the other parameters: {@code fromHour} and {@code toHour} of
 * CHECKINS_IN_HOURS (hours of the app time zone; the window is {@code [fromHour, toHour)} and wraps midnight when
 * {@code fromHour > toHour}) and {@code categories} of CATEGORY_DISTINCT_PLACES. The other types take no parameter.
 *
 * @param target what the progress must reach, always positive
 * @param fromHour first hour of CHECKINS_IN_HOURS
 * @param toHour hour at which CHECKINS_IN_HOURS ends (exclusive)
 * @param categories categories of CATEGORY_DISTINCT_PLACES
 */
record ChallengeRule(
        ChallengeRuleType type, int target, Integer fromHour, Integer toHour, List<PlaceCategoryCode> categories) {

    /** The stored form: the JSON keys of {@code rule_params}. Unknown keys are rejected so a typo cannot pass silently. */
    private record Params(Integer fromHour, Integer toHour, List<String> categories) {}

    private static final JsonMapper JSON =
            JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    /**
     * Parses and validates a rule.
     *
     * @throws IllegalArgumentException when a parameter the type needs is missing or out of range, a parameter the type does
     *     not use is present, or the JSON is malformed
     */
    static ChallengeRule parse(ChallengeRuleType type, int target, String json) {
        Params p;
        try {
            p = JSON.readValue(json == null || json.isBlank() ? "{}" : json, Params.class);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("rule_params of " + type + " cannot be read");
        }
        if (target <= 0) {
            throw new IllegalArgumentException("The target of " + type + " must be positive");
        }
        boolean hours = type == ChallengeRuleType.CHECKINS_IN_HOURS;
        boolean categories = type == ChallengeRuleType.CATEGORY_DISTINCT_PLACES;
        if (hours) {
            require(validHour(p.fromHour()), type, "fromHour");
            require(validHour(p.toHour()) && !p.toHour().equals(p.fromHour()), type, "toHour");
        } else {
            require(p.fromHour() == null && p.toHour() == null, type, "fromHour and toHour are not used");
        }
        if (categories) {
            require(p.categories() != null && !p.categories().isEmpty(), type, "categories");
        } else {
            require(p.categories() == null, type, "categories is not used");
        }
        List<PlaceCategoryCode> codes = p.categories() == null ? List.of()
                : p.categories().stream().map(name -> category(type, name)).distinct().toList();
        return new ChallengeRule(type, target, p.fromHour(), p.toHour(), codes);
    }

    /** What {@code current} and {@code target} count (CHL-9). */
    ChallengeUnit unit() {
        return switch (type) {
            case CHECKINS_IN_HOURS, PHOTO_CHECKINS, WEEKEND_CHECKINS, TOTAL_CHECKINS -> ChallengeUnit.CHECKINS;
            case CONSECUTIVE_DAYS -> ChallengeUnit.DAYS;
            case BADGES_EARNED -> ChallengeUnit.BADGES;
            case CATEGORY_DISTINCT_PLACES -> ChallengeUnit.PLACES;
            case NEW_CITIES -> ChallengeUnit.CITIES;
        };
    }

    /** Whether the hour window wraps midnight (21 to 6). */
    boolean wrapsMidnight() {
        return fromHour != null && toHour != null && fromHour > toHour;
    }

    private static PlaceCategoryCode category(ChallengeRuleType type, String name) {
        try {
            return PlaceCategoryCode.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("rule_params of " + type + ": unknown category");
        }
    }

    private static boolean validHour(Integer hour) {
        return hour != null && hour >= 0 && hour <= 23;
    }

    private static void require(boolean ok, ChallengeRuleType type, String key) {
        if (!ok) {
            throw new IllegalArgumentException("rule_params of " + type + ": " + key + " is missing or invalid");
        }
    }
}

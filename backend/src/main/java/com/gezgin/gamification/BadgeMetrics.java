package com.gezgin.gamification;

import com.gezgin.place.PlaceCategoryCode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The numbers the count-based rules compare with their targets (BR-7.4, BR-7.6) for one user, read from the check-ins when
 * first asked and remembered for the rest of the evaluation, so every distinct measure costs one statement however many
 * badges use it. Only scoring-eligible, non-deleted check-ins count.
 */
final class BadgeMetrics {

    private final BadgeRepository repository;
    private final UUID userId;
    private final String zone;
    private final Map<String, Integer> memo = new HashMap<>();

    BadgeMetrics(BadgeRepository repository, UUID userId, String zone) {
        this.repository = repository;
        this.userId = userId;
        this.zone = zone;
    }

    /**
     * What the user has so far toward {@code rule} (not capped). Rules decided by a check-in at a place (landmark, city) and
     * the monthly rule have no count: they are 0 until earned.
     */
    int current(BadgeRule rule) {
        return switch (rule.type()) {
            case FIRST_CHECKIN -> memo("scoring", () -> repository.scoringCheckIns(userId));
            case DISTINCT_PLACES -> memo("places", () -> repository.distinctPlaces(userId));
            case DISTINCT_CITIES -> memo("cities", () -> repository.distinctCities(userId));
            case DISTINCT_COUNTRIES -> memo("countries", () -> repository.distinctCountries(userId));
            case ALL_TR_PROVINCES -> memo("provinces", () -> repository.distinctProvinces(userId));
            case PHOTO_CHECKINS -> memo("photos", () -> repository.photoCheckIns(userId));
            case NIGHT_CHECKINS -> memo("hours:" + rule.fromHour() + "-" + rule.toHour(),
                    () -> repository.hourWindowCheckIns(userId, rule.fromHour(), rule.toHour(), zone));
            case CATEGORY_DISTINCT_PLACES -> memo("categories:" + categoryKey(rule.categories()),
                    () -> repository.categoryPlaces(userId, rule.categories()));
            case LANDMARK_ZONE, CITY_VISIT, MONTHLY_RANK -> 0;
        };
    }

    /** What the rule needs (BR-7.6): the count, 1 for the rules without one, the number of provinces for the provinces badge. */
    int target(BadgeRule rule) {
        return switch (rule.type()) {
            case DISTINCT_PLACES, DISTINCT_CITIES, DISTINCT_COUNTRIES, PHOTO_CHECKINS, NIGHT_CHECKINS,
                    CATEGORY_DISTINCT_PLACES -> rule.count();
            case ALL_TR_PROVINCES -> memo("provinceTotal", repository::provinceCount);
            case LANDMARK_ZONE, CITY_VISIT, FIRST_CHECKIN, MONTHLY_RANK -> 1;
        };
    }

    /** Whether a count-based rule is met. Landmark, city and monthly rules are never met by counting. */
    boolean met(BadgeRule rule) {
        return !rule.isPlaceRule() && rule.type() != com.gezgin.gamification.GamificationViews.BadgeRuleType.MONTHLY_RANK
                && current(rule) >= target(rule);
    }

    private static String categoryKey(List<PlaceCategoryCode> categories) {
        return categories.stream().map(Enum::name).sorted().reduce((a, b) -> a + "," + b).orElse("");
    }

    private int memo(String key, java.util.function.IntSupplier supplier) {
        return memo.computeIfAbsent(key, k -> supplier.getAsInt());
    }
}

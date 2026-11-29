package com.gezgin.gamification;

import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.place.PlaceCategoryCode;
import java.util.List;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * The rule of a badge as data (BR-7.1, BR-7.3): the type and the parameters read from {@code badge.rule_params}. The keys of
 * each type are documented in DATA_MODEL section 10. Nothing about thresholds, zones or hours is written in code; this
 * record only parses and validates what the row says.
 *
 * @param latitude {@code lat} of LANDMARK_ZONE
 * @param longitude {@code lng} of LANDMARK_ZONE
 * @param radiusMeters {@code radiusMeters} of LANDMARK_ZONE
 * @param countryCode {@code countryCode} of CITY_VISIT
 * @param provinceCode {@code provinceCode} of CITY_VISIT in Turkey
 * @param adminArea {@code adminArea} of CITY_VISIT outside Turkey (compared case-insensitively)
 * @param count {@code n} of the count rules
 * @param fromHour {@code fromHour} of NIGHT_CHECKINS
 * @param toHour {@code toHour} of NIGHT_CHECKINS
 * @param categories {@code categories} of CATEGORY_DISTINCT_PLACES
 * @param rank {@code rank} of MONTHLY_RANK
 */
record BadgeRule(
        BadgeRuleType type,
        Double latitude,
        Double longitude,
        Integer radiusMeters,
        String countryCode,
        String provinceCode,
        String adminArea,
        Integer count,
        Integer fromHour,
        Integer toHour,
        List<PlaceCategoryCode> categories,
        Integer rank) {

    /** The stored form: the JSON keys of {@code rule_params}. Unknown keys are rejected so a typo cannot pass silently. */
    private record Params(Double lat, Double lng, Integer radiusMeters, String countryCode, String provinceCode,
            String adminArea, Integer n, Integer fromHour, Integer toHour, List<String> categories, Integer rank) {}

    private static final JsonMapper JSON =
            JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    /**
     * Parses and validates the parameters of a rule.
     *
     * @throws IllegalArgumentException when a parameter the type needs is missing or out of range, or the JSON is malformed
     */
    static BadgeRule parse(BadgeRuleType type, String json) {
        Params p;
        try {
            p = JSON.readValue(json == null || json.isBlank() ? "{}" : json, Params.class);
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("rule_params of " + type + " cannot be read");
        }
        switch (type) {
            case LANDMARK_ZONE -> {
                require(p.lat() != null && p.lat() >= -90 && p.lat() <= 90, type, "lat");
                require(p.lng() != null && p.lng() >= -180 && p.lng() <= 180, type, "lng");
                require(p.radiusMeters() != null && p.radiusMeters() > 0, type, "radiusMeters");
            }
            case CITY_VISIT -> {
                require(p.countryCode() != null && p.countryCode().length() == 2, type, "countryCode");
                require(notBlank(p.provinceCode()) || notBlank(p.adminArea()), type, "provinceCode or adminArea");
            }
            case DISTINCT_PLACES, DISTINCT_CITIES, DISTINCT_COUNTRIES, PHOTO_CHECKINS ->
                    require(p.n() != null && p.n() > 0, type, "n");
            case NIGHT_CHECKINS -> {
                require(p.n() != null && p.n() > 0, type, "n");
                require(validHour(p.fromHour()), type, "fromHour");
                require(validHour(p.toHour()) && !p.toHour().equals(p.fromHour()), type, "toHour");
            }
            case CATEGORY_DISTINCT_PLACES -> {
                require(p.n() != null && p.n() > 0, type, "n");
                require(p.categories() != null && !p.categories().isEmpty(), type, "categories");
            }
            case MONTHLY_RANK -> require(p.rank() != null && p.rank() >= 1, type, "rank");
            case FIRST_CHECKIN, ALL_TR_PROVINCES -> { }
        }
        List<PlaceCategoryCode> categories = p.categories() == null ? List.of()
                : p.categories().stream().map(name -> category(type, name)).toList();
        return new BadgeRule(type, p.lat(), p.lng(), p.radiusMeters(), p.countryCode(), p.provinceCode(), p.adminArea(),
                p.n(), p.fromHour(), p.toHour(), categories, p.rank());
    }

    private static PlaceCategoryCode category(BadgeRuleType type, String name) {
        try {
            return PlaceCategoryCode.valueOf(name);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("rule_params of " + type + ": unknown category");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private static boolean validHour(Integer hour) {
        return hour != null && hour >= 0 && hour <= 23;
    }

    private static void require(boolean ok, BadgeRuleType type, String key) {
        if (!ok) {
            throw new IllegalArgumentException("rule_params of " + type + ": " + key + " is missing or invalid");
        }
    }

    /** Whether this rule is decided by a check-in at a place rather than by a count (BR-7.4). */
    boolean isPlaceRule() {
        return type == BadgeRuleType.LANDMARK_ZONE || type == BadgeRuleType.CITY_VISIT;
    }
}

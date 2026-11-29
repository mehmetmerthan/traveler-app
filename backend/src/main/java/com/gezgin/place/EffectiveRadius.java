package com.gezgin.place;

/** The check-in radius rule of BR-2: place override, else category value, else {@code checkin.defaultRadiusMeters}. */
public final class EffectiveRadius {

    private EffectiveRadius() {}

    /**
     * @param placeOverride the place's own radius, null when it has none
     * @param categoryRadius the category's radius, null when it has none
     * @param defaultRadius the {@code checkin.defaultRadiusMeters} setting
     */
    public static int resolve(Integer placeOverride, Integer categoryRadius, int defaultRadius) {
        if (placeOverride != null) {
            return placeOverride;
        }
        if (categoryRadius != null) {
            return categoryRadius;
        }
        return defaultRadius;
    }
}

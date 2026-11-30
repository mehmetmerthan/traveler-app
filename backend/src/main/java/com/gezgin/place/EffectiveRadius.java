package com.gezgin.place;

/**
 * The check-in radius rule of BR-2: place override, else the category's fixed radius, else the setting of the
 * category's class ({@code checkin.wideAreaRadiusMeters} or {@code checkin.defaultRadiusMeters}).
 */
public final class EffectiveRadius {

    private EffectiveRadius() {}

    /**
     * @param placeOverride the place's own radius, null when it has none
     * @param categoryFixed the category's fixed radius, null when it has none (every seeded category)
     * @param radiusClass the category's class; null counts as the default class
     * @param defaultRadius the {@code checkin.defaultRadiusMeters} setting
     * @param wideAreaRadius the {@code checkin.wideAreaRadiusMeters} setting
     */
    public static int resolve(Integer placeOverride, Integer categoryFixed, RadiusClass radiusClass, int defaultRadius,
            int wideAreaRadius) {
        if (placeOverride != null) {
            return placeOverride;
        }
        if (categoryFixed != null) {
            return categoryFixed;
        }
        return radiusClass == RadiusClass.WIDE ? wideAreaRadius : defaultRadius;
    }
}

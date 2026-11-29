package com.gezgin.place;

import java.util.Locale;

/** The 16 place categories (SEED_CATALOG section 1); the GraphQL enum {@code PlaceCategoryCode} and the {@code place_category} codes. */
public enum PlaceCategoryCode {
    HISTORIC_SITE,
    MUSEUM,
    ANCIENT_CITY,
    MONUMENT,
    PLACE_OF_WORSHIP,
    NATURAL_SITE,
    PARK,
    RESTAURANT,
    CAFE,
    SHOPPING_MALL,
    UNIVERSITY,
    HOTEL,
    AIRPORT,
    TRAIN_STATION,
    TOURIST_AREA,
    OTHER;

    /** The lowercase code with hyphens, for example {@code historic-site} (API contract: {@code PlaceCategory.iconKey}). */
    public String iconKey() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}

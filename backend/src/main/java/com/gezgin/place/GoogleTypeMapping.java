package com.gezgin.place;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps Google Places API (New) place types to the 16 categories (BR-18.4, SEED_CATALOG section 1). The type names are
 * those of the current "Place types" documentation (Table A, plus the Table B types that appear in responses:
 * {@code place_of_worship}, {@code natural_feature}). A type that is not listed maps to nothing; a place with no mapped
 * type is {@code OTHER}. Google has no type for an archaeological site, so ANCIENT_CITY is only set by seed or admin.
 *
 * <p>Choice among several types: the {@code primaryType} and then the {@code types} in response order are mapped one by
 * one and the first specific category wins; {@code tourist_attraction} (TOURIST_AREA) is generic and only used when no
 * other type maps, so a mosque that is also an attraction stays a place of worship.
 */
final class GoogleTypeMapping {

    private static final Map<String, PlaceCategoryCode> TYPES = new HashMap<>();

    static {
        put(PlaceCategoryCode.HISTORIC_SITE, "historical_landmark", "historical_place", "cultural_landmark", "castle");
        put(PlaceCategoryCode.MUSEUM, "museum", "art_gallery", "art_museum", "history_museum");
        put(PlaceCategoryCode.MONUMENT, "monument", "sculpture");
        put(PlaceCategoryCode.PLACE_OF_WORSHIP, "mosque", "church", "synagogue", "hindu_temple", "buddhist_temple",
                "shinto_shrine", "place_of_worship");
        put(PlaceCategoryCode.NATURAL_SITE, "national_park", "state_park", "beach", "hiking_area", "natural_feature",
                "nature_preserve", "mountain_peak", "lake", "river", "island", "woods", "scenic_spot", "wildlife_refuge");
        put(PlaceCategoryCode.PARK, "park", "city_park", "garden", "botanical_garden", "dog_park", "picnic_ground");
        put(PlaceCategoryCode.CAFE, "cafe", "coffee_shop", "coffee_stand", "coffee_roastery", "cat_cafe", "dog_cafe",
                "bakery", "tea_house", "pastry_shop", "cake_shop", "dessert_shop", "ice_cream_shop", "juice_shop");
        put(PlaceCategoryCode.RESTAURANT, "restaurant", "bistro", "steak_house", "diner", "gastropub", "kebab_shop",
                "food_court", "cafeteria", "meal_takeaway", "meal_delivery", "sandwich_shop", "noodle_shop", "deli",
                "bar_and_grill", "pizza_delivery", "buffet_restaurant", "fast_food_restaurant", "fine_dining_restaurant",
                "family_restaurant", "seafood_restaurant", "turkish_restaurant", "breakfast_restaurant",
                "brunch_restaurant", "american_restaurant", "asian_restaurant", "chinese_restaurant",
                "french_restaurant", "greek_restaurant", "indian_restaurant", "italian_restaurant",
                "japanese_restaurant", "korean_restaurant", "lebanese_restaurant", "mediterranean_restaurant",
                "mexican_restaurant", "middle_eastern_restaurant", "pizza_restaurant", "hamburger_restaurant",
                "sushi_restaurant", "thai_restaurant", "vegan_restaurant", "vegetarian_restaurant");
        put(PlaceCategoryCode.SHOPPING_MALL, "shopping_mall");
        put(PlaceCategoryCode.UNIVERSITY, "university");
        put(PlaceCategoryCode.HOTEL, "hotel", "lodging", "resort_hotel", "extended_stay_hotel", "hostel", "motel",
                "guest_house", "inn", "bed_and_breakfast");
        put(PlaceCategoryCode.AIRPORT, "airport", "international_airport");
        put(PlaceCategoryCode.TRAIN_STATION, "train_station");
        put(PlaceCategoryCode.TOURIST_AREA, "tourist_attraction", "visitor_center");
    }

    private GoogleTypeMapping() {}

    private static void put(PlaceCategoryCode category, String... types) {
        for (String type : types) {
            TYPES.put(type, category);
        }
    }

    /** The category of one Google type, or null when the type is not mapped. */
    static PlaceCategoryCode categoryOfType(String type) {
        return TYPES.get(type);
    }

    /** The category for a place with this primary type and these types (either may be null or empty). */
    static PlaceCategoryCode categoryOf(String primaryType, List<String> types) {
        PlaceCategoryCode generic = null;
        if (primaryType != null) {
            PlaceCategoryCode mapped = TYPES.get(primaryType);
            if (mapped != null && mapped != PlaceCategoryCode.TOURIST_AREA) {
                return mapped;
            }
            generic = mapped;
        }
        if (types != null) {
            for (String type : types) {
                PlaceCategoryCode mapped = TYPES.get(type);
                if (mapped == null) {
                    continue;
                }
                if (mapped != PlaceCategoryCode.TOURIST_AREA) {
                    return mapped;
                }
                generic = mapped;
            }
        }
        return generic != null ? generic : PlaceCategoryCode.OTHER;
    }

    /** Every mapped type, for tests that check the table against the 16 categories. */
    static Map<PlaceCategoryCode, Set<String>> byCategory() {
        Map<PlaceCategoryCode, Set<String>> result = new EnumMap<>(PlaceCategoryCode.class);
        TYPES.forEach((type, category) -> result.computeIfAbsent(category, c -> new java.util.TreeSet<>()).add(type));
        return result;
    }
}

package com.gezgin.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** BR-18.4: provider types map to the 16 categories; unknown types are OTHER. Type names are those of the Places API (New). */
class GoogleTypeMappingTest {

    @ParameterizedTest(name = "{0} maps to {1}")
    @CsvSource({
            "historical_landmark, HISTORIC_SITE",
            "historical_place, HISTORIC_SITE",
            "museum, MUSEUM",
            "art_gallery, MUSEUM",
            "monument, MONUMENT",
            "mosque, PLACE_OF_WORSHIP",
            "church, PLACE_OF_WORSHIP",
            "synagogue, PLACE_OF_WORSHIP",
            "hindu_temple, PLACE_OF_WORSHIP",
            "place_of_worship, PLACE_OF_WORSHIP",
            "national_park, NATURAL_SITE",
            "beach, NATURAL_SITE",
            "hiking_area, NATURAL_SITE",
            "natural_feature, NATURAL_SITE",
            "park, PARK",
            "garden, PARK",
            "restaurant, RESTAURANT",
            "turkish_restaurant, RESTAURANT",
            "cafe, CAFE",
            "coffee_shop, CAFE",
            "bakery, CAFE",
            "shopping_mall, SHOPPING_MALL",
            "university, UNIVERSITY",
            "hotel, HOTEL",
            "lodging, HOTEL",
            "airport, AIRPORT",
            "train_station, TRAIN_STATION",
            "tourist_attraction, TOURIST_AREA"
    })
    void mapsTheTypesOfTheCatalogHints(String type, PlaceCategoryCode expected) {
        assertThat(GoogleTypeMapping.categoryOfType(type)).isEqualTo(expected);
    }

    @Test
    void unknownTypesAreOther() {
        assertThat(GoogleTypeMapping.categoryOf("atm", List.of("atm", "finance", "point_of_interest", "establishment")))
                .isEqualTo(PlaceCategoryCode.OTHER);
        assertThat(GoogleTypeMapping.categoryOf(null, List.of())).isEqualTo(PlaceCategoryCode.OTHER);
        assertThat(GoogleTypeMapping.categoryOf(null, null)).isEqualTo(PlaceCategoryCode.OTHER);
    }

    @Test
    void thePrimaryTypeWinsOverTheOtherTypes() {
        assertThat(GoogleTypeMapping.categoryOf("cafe", List.of("restaurant", "cafe", "food"))).isEqualTo(PlaceCategoryCode.CAFE);
    }

    @Test
    void theGenericAttractionTypeNeverHidesASpecificOne() {
        assertThat(GoogleTypeMapping.categoryOf("tourist_attraction", List.of("tourist_attraction", "museum")))
                .isEqualTo(PlaceCategoryCode.MUSEUM);
        assertThat(GoogleTypeMapping.categoryOf(null, List.of("tourist_attraction", "mosque")))
                .isEqualTo(PlaceCategoryCode.PLACE_OF_WORSHIP);
        assertThat(GoogleTypeMapping.categoryOf("tourist_attraction", List.of("tourist_attraction", "point_of_interest")))
                .isEqualTo(PlaceCategoryCode.TOURIST_AREA);
    }

    @Test
    void everyCategoryButTheSeedOnlyOnesHasAtLeastOneType() {
        Set<PlaceCategoryCode> mapped = GoogleTypeMapping.byCategory().keySet();

        // Google has no archaeological-site type, and OTHER is the fallback itself.
        for (PlaceCategoryCode code : PlaceCategoryCode.values()) {
            if (code != PlaceCategoryCode.ANCIENT_CITY && code != PlaceCategoryCode.OTHER) {
                assertThat(mapped).contains(code);
            }
        }
        assertThat(mapped).doesNotContain(PlaceCategoryCode.ANCIENT_CITY, PlaceCategoryCode.OTHER);
    }
}

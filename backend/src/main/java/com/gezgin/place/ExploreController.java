package com.gezgin.place;

import com.gezgin.common.error.NotImplementedException;
import com.gezgin.place.ExploreViews.CityConnectionView;
import com.gezgin.place.ExploreViews.CityPlaceGroup;
import com.gezgin.place.ExploreViews.CityPlaceGroupInfoView;
import com.gezgin.place.ExploreViews.CityView;
import com.gezgin.place.ExploreViews.ExploreSectionKind;
import com.gezgin.place.ExploreViews.ExplorePlaceConnectionView;
import com.gezgin.place.ExploreViews.ExploreSectionView;
import com.gezgin.place.ExploreViews.PlaceConnectionView;
import com.gezgin.place.PlaceInputs.PositionInput;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Stub resolvers of city search, the explore sections and the city page (API_CONTRACT section 10, "Search, explore and
 * city"). P4-05 replaces every body; until then each answers NOT_IMPLEMENTED. None is public.
 */
@Controller
class ExploreController {

    @QueryMapping
    CityConnectionView searchCities(@Argument String text, @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("searchCities");
    }

    @QueryMapping
    List<ExploreSectionView> exploreSections(@Argument PositionInput position) {
        throw new NotImplementedException("exploreSections");
    }

    @QueryMapping
    ExplorePlaceConnectionView exploreSection(@Argument ExploreSectionKind kind, @Argument PositionInput position,
            @Argument Integer first, @Argument String after) {
        throw new NotImplementedException("exploreSection");
    }

    @QueryMapping
    CityView city(@Argument String code) {
        throw new NotImplementedException("city");
    }

    /** {@code City.badge}: null until the badge catalog exists (Phase 5, BR-7). */
    @SchemaMapping(typeName = "City", field = "badge")
    Object badge(CityView city) {
        return null;
    }

    @SchemaMapping(typeName = "City", field = "placeGroups")
    List<CityPlaceGroupInfoView> placeGroups(CityView city) {
        throw new NotImplementedException("City.placeGroups");
    }

    @SchemaMapping(typeName = "City", field = "places")
    PlaceConnectionView places(CityView city, @Argument CityPlaceGroup group, @Argument Integer first,
            @Argument String after) {
        throw new NotImplementedException("City.places");
    }
}

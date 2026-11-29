package com.gezgin.place;

import com.gezgin.common.security.CurrentUser;
import com.gezgin.place.ExploreViews.CityConnectionView;
import com.gezgin.place.ExploreViews.CityPlaceGroup;
import com.gezgin.place.ExploreViews.CityPlaceGroupInfoView;
import com.gezgin.place.ExploreViews.CityView;
import com.gezgin.place.ExploreViews.ExplorePlaceConnectionView;
import com.gezgin.place.ExploreViews.ExploreSectionKind;
import com.gezgin.place.ExploreViews.ExploreSectionView;
import com.gezgin.place.ExploreViews.PlaceConnectionView;
import com.gezgin.place.PlaceInputs.PositionInput;
import java.util.List;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of city search, the explore sections and the city page (API_CONTRACT section 10, "Search, explore and city").
 * Thin by design: the rules are in {@link ExploreService}. None is public, so anonymous callers are answered UNAUTHENTICATED
 * before a resolver runs. User search is {@code SocialController.searchUsers}.
 */
@Controller
class ExploreController {

    private final ExploreService explore;

    ExploreController(ExploreService explore) {
        this.explore = explore;
    }

    @QueryMapping
    CityConnectionView searchCities(@Argument String text, @Argument Integer first, @Argument String after) {
        return explore.searchCities(CurrentUser.require().userId(), text, first, after);
    }

    @QueryMapping
    List<ExploreSectionView> exploreSections(@Argument PositionInput position) {
        return explore.sections(CurrentUser.require().userId(), position);
    }

    @QueryMapping
    ExplorePlaceConnectionView exploreSection(@Argument ExploreSectionKind kind, @Argument PositionInput position,
            @Argument Integer first, @Argument String after) {
        return explore.section(CurrentUser.require().userId(), kind, position, first, after);
    }

    @QueryMapping
    CityView city(@Argument String code) {
        CurrentUser.require();
        return explore.city(code);
    }

    /** {@code City.badge}: null until the badge catalog exists (Phase 5, BR-7). */
    @SchemaMapping(typeName = "City", field = "badge")
    Object badge(CityView city) {
        return null;
    }

    @SchemaMapping(typeName = "City", field = "placeGroups")
    List<CityPlaceGroupInfoView> placeGroups(CityView city) {
        return explore.groups(city);
    }

    @SchemaMapping(typeName = "City", field = "places")
    PlaceConnectionView places(CityView city, @Argument CityPlaceGroup group, @Argument Integer first,
            @Argument String after) {
        return explore.cityPlaces(CurrentUser.require().userId(), city, group, first, after);
    }
}

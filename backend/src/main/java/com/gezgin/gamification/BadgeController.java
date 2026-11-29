package com.gezgin.gamification;

import com.gezgin.gamification.GamificationViews.BadgeView;
import com.gezgin.notification.NotificationViews.NotificationView;
import com.gezgin.place.ExploreViews.CityView;
import com.gezgin.place.PlaceViews.PlaceView;
import graphql.schema.DataFetchingEnvironment;
import java.util.List;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers that embed a badge in the types of other modules (API_CONTRACT section 10): the badges obtainable at a place
 * (BR-7.8), the badge of a city and the badge of a notification. The catalog (every badge and the tier amounts) is read once
 * per request and kept in the GraphQL context, so a list of places, cities or notifications does not read it again for
 * every item. Catalog data is not content of a user, so nothing here depends on the viewer.
 */
@Controller
class BadgeController {

    private static final String CATALOG_KEY = "gezgin.badgeCatalog";

    private final BadgeQueries queries;

    BadgeController(BadgeQueries queries) {
        this.queries = queries;
    }

    private BadgeCatalog catalog(DataFetchingEnvironment environment) {
        return environment.getGraphQlContext().computeIfAbsent(CATALOG_KEY, key -> queries.catalog());
    }

    /** {@code Place.obtainableBadges}: the active badges a valid check-in here can earn, landmark zones first (BR-7.8). */
    @SchemaMapping(typeName = "Place", field = "obtainableBadges")
    List<BadgeView> obtainableBadges(PlaceView place, DataFetchingEnvironment environment) {
        return catalog(environment).obtainableAt(place.latitude(), place.longitude(), place.countryCode(),
                place.provinceCode(), place.adminArea());
    }

    /** {@code City.badge}: the city badge of a city, null when the city has none (cities outside the catalog). */
    @SchemaMapping(typeName = "City", field = "badge")
    BadgeView cityBadge(CityView city, DataFetchingEnvironment environment) {
        String area = city.provinceCode() == null ? city.name() : null;
        return catalog(environment).cityBadge(city.countryCode(), city.provinceCode(), area);
    }

    /**
     * {@code Notification.badge}: the badge of a BADGE_EARNED or MONTHLY_CHAMPION notification, also when it has been
     * deactivated since (it is a record of what happened); the month names a monthly winner badge.
     */
    @SchemaMapping(typeName = "Notification", field = "badge")
    BadgeView notificationBadge(NotificationView notification, DataFetchingEnvironment environment) {
        return notification.badgeId() == null ? null : catalog(environment).view(notification.badgeId(), notification.month());
    }
}

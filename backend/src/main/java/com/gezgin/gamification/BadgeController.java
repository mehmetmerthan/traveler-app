package com.gezgin.gamification;

import java.util.List;
import org.springframework.graphql.data.method.annotation.SchemaMapping;
import org.springframework.stereotype.Controller;

/**
 * Resolvers of the gamification shapes that exist before Phase 5 (API_CONTRACT section 10). Until the badge catalog is
 * implemented no place offers a badge, which the contract defines as an empty list, not an error.
 */
@Controller
class BadgeController {

    /** {@code Place.obtainableBadges}: empty until P5-02 (BR-7.8). */
    @SchemaMapping(typeName = "Place", field = "obtainableBadges")
    List<Object> obtainableBadges(Object place) {
        return List.of();
    }
}

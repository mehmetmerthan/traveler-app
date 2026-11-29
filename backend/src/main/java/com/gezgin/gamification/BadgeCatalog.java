package com.gezgin.gamification;

import com.gezgin.checkin.PointReason;
import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.i18n.Language;
import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.gamification.GamificationViews.BadgeView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * The badge definitions of one request (every badge, in catalog order) with the language and the tier amounts needed to turn
 * them into {@link BadgeView}s. It is read once per request, so a list of places or notifications costs a fixed number of
 * statements, however long.
 */
final class BadgeCatalog {

    private final Map<UUID, BadgeDefinition> byId = new LinkedHashMap<>();
    private final Language language;
    private final ToIntFunction<PointReason> tierAmount;

    BadgeCatalog(List<BadgeDefinition> all, Map<PointReason, Integer> tierAmounts, Language language) {
        all.forEach(badge -> byId.put(badge.id(), badge));
        this.language = language;
        this.tierAmount = reason -> {
            Integer amount = tierAmounts.get(reason);
            if (amount == null) {
                throw new IllegalStateException("No point rule " + reason);
            }
            return amount;
        };
    }

    Language language() {
        return language;
    }

    BadgeDefinition get(UUID id) {
        return byId.get(id);
    }

    List<BadgeDefinition> active() {
        return byId.values().stream().filter(BadgeDefinition::active).toList();
    }

    /** The view of a badge; {@code month} (YYYY-MM) names a monthly winner badge's month in its name. Null when unknown. */
    BadgeView view(UUID id, String month) {
        BadgeDefinition badge = byId.get(id);
        return badge == null ? null : view(badge, month);
    }

    BadgeView view(BadgeDefinition badge, String month) {
        return new BadgeView(badge.id(), badge.code(), BadgeTexts.name(badge, month, language), badge.group(),
                badge.tier(), badge.artworkKey(), badge.reward(tierAmount), badge.description(language),
                badge.inCollection());
    }

    /** The views of the badges with these ids, in the order given; an id that is not a badge is left out. */
    List<BadgeView> views(List<UUID> ids) {
        List<BadgeView> views = new ArrayList<>();
        for (UUID id : ids) {
            BadgeView view = view(id, null);
            if (view != null) {
                views.add(view);
            }
        }
        return views;
    }

    /**
     * The active badges a valid check-in at a place can earn (BR-7.8, PLC-1, PLC-2): the landmark zones that contain the
     * place, then the city badge of its city, in catalog order. Decided by the same rules as the evaluation
     * ({@code BadgeEngine}), so what is offered is what is earned.
     */
    List<BadgeView> obtainableAt(double latitude, double longitude, String countryCode, String provinceCode,
            String adminArea) {
        List<BadgeView> landmarks = new ArrayList<>();
        List<BadgeView> cities = new ArrayList<>();
        for (BadgeDefinition badge : active()) {
            BadgeRule rule = badge.rule();
            if (rule.type() == BadgeRuleType.LANDMARK_ZONE
                    && GeoDistance.meters(rule.latitude(), rule.longitude(), latitude, longitude) <= rule.radiusMeters()) {
                landmarks.add(view(badge, null));
            } else if (rule.type() == BadgeRuleType.CITY_VISIT
                    && BadgeEngine.inCity(rule, countryCode, provinceCode, adminArea)) {
                cities.add(view(badge, null));
            }
        }
        landmarks.addAll(cities);
        return landmarks;
    }

    /** The active city badge of a city (the province in Turkey, the area elsewhere), or null. */
    BadgeView cityBadge(String countryCode, String provinceCode, String adminArea) {
        for (BadgeDefinition badge : active()) {
            if (badge.rule().type() == BadgeRuleType.CITY_VISIT
                    && BadgeEngine.inCity(badge.rule(), countryCode, provinceCode, adminArea)) {
                return view(badge, null);
            }
        }
        return null;
    }
}

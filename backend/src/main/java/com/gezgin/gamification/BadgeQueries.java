package com.gezgin.gamification;

import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.i18n.Language;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.gamification.BadgeRepository.EarnedRow;
import com.gezgin.gamification.GamificationViews.BadgeCollectionView;
import com.gezgin.gamification.GamificationViews.BadgeConditionView;
import com.gezgin.gamification.GamificationViews.BadgeDetailView;
import com.gezgin.gamification.GamificationViews.BadgeProgressView;
import com.gezgin.gamification.GamificationViews.BadgeRuleType;
import com.gezgin.gamification.GamificationViews.BadgeView;
import com.gezgin.gamification.GamificationViews.UserBadgeView;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.place.PlaceViews.CategoryView;
import com.gezgin.place.PlaceViews.PlaceView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * The reads of the badge contract (API_CONTRACT section 10, D-074): the collection page of a user, the detail of one badge
 * and the catalog views other types embed. Badges and their progress are content of the subject user (BR-12.7): the subject
 * is looked up through {@link ProfileDirectory}, which asks the single visibility policy (BR-12.8), and nothing of the
 * user's state is read when that says the content is hidden. These methods are deliberately not transactional: each
 * statement is a read of its own, and a {@code NOT_FOUND} raised here must not mark a caller's transaction rollback-only.
 */
@Service
class BadgeQueries {

    private static final Pattern MONTH = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private final BadgeRepository repository;
    private final PointRules rules;
    private final ProfileDirectory profiles;
    private final PlaceDirectory places;
    private final GezginProperties properties;
    private final ZoneId appZone;

    BadgeQueries(BadgeRepository repository, PointRules rules, ProfileDirectory profiles, PlaceDirectory places,
            GezginProperties properties, ZoneId appZoneId) {
        this.repository = repository;
        this.rules = rules;
        this.profiles = profiles;
        this.places = places;
        this.properties = properties;
        this.appZone = appZoneId;
    }

    Language language() {
        return ClientRequest.preferredLanguage().orElse(properties.defaultLanguage());
    }

    /** Every badge with the amounts and the language of this request. */
    BadgeCatalog catalog() {
        return new BadgeCatalog(repository.all(), rules.all(), language());
    }

    // ---- the collection (BDG-7) ---------------------------------------------------------------

    /** The badges page of a user: {@code NOT_FOUND} for a user that does not exist for the viewer, empty lists when hidden. */
    BadgeCollectionView collection(UUID viewerId, String userIdText) {
        UUID target = requireId(userIdText, "userId");
        UserView user = profiles.user(viewerId, target).orElseThrow(() -> new NotFoundException("No such user"));
        BadgeCatalog catalog = catalog();
        List<BadgeDefinition> collection = catalog.active().stream().filter(BadgeDefinition::inCollection).toList();
        int total = collection.size();
        if (!user.visibility().canSeeContent()) {
            return new BadgeCollectionView(List.of(), user.earnedBadgesCount(), total, user.hometown(), List.of(), true);
        }
        Map<UUID, EarnedRow> earned = repository.earnedPlain(target);
        BadgeMetrics metrics = new BadgeMetrics(repository, target, appZone.getId());
        List<UserBadgeView> rows = new ArrayList<>(total);
        for (BadgeDefinition badge : collection) {
            EarnedRow row = earned.get(badge.id());
            rows.add(new UserBadgeView(catalog.view(badge, null), row != null, row == null ? null : row.earnedAt(), null,
                    progress(badge, row != null, metrics)));
        }
        List<UserBadgeView> monthly = new ArrayList<>();
        for (EarnedRow row : repository.earnedMonthly(target)) {
            BadgeDefinition badge = catalog.get(row.badgeId());
            if (badge != null) {
                monthly.add(new UserBadgeView(catalog.view(badge, row.month()), true, row.earnedAt(), row.month(),
                        progress(badge, true, metrics)));
            }
        }
        return new BadgeCollectionView(rows, user.earnedBadgesCount(), total, user.hometown(), monthly, false);
    }

    // ---- the detail (BDG-8) -------------------------------------------------------------------

    /**
     * One badge with a user's state. The catalog data of a known active badge is shown whatever the privacy of the user; the
     * state only when the user's content is visible to the viewer. An unknown or inactive badge is {@code NOT_FOUND}.
     */
    BadgeDetailView detail(UUID viewerId, String idText, String userIdText, String monthText) {
        UUID badgeId = requireId(idText, "id");
        UUID target = userIdText == null ? viewerId : requireId(userIdText, "userId");
        String month = null;
        if (monthText != null) {
            month = monthText.strip();
            if (!MONTH.matcher(month).matches()) {
                throw new ValidationFailedException("month", "Format");
            }
        }
        BadgeCatalog catalog = catalog();
        BadgeDefinition badge = Optional.ofNullable(catalog.get(badgeId)).filter(BadgeDefinition::active)
                .orElseThrow(() -> new NotFoundException("No such badge"));
        UserView user = profiles.user(viewerId, target).orElseThrow(() -> new NotFoundException("No such user"));
        BadgeConditionView condition = condition(badge, catalog.language());
        PlaceView relatedPlace = relatedPlace(viewerId, badge);
        var relatedCity = relatedCity(badge);
        if (!user.visibility().canSeeContent()) {
            return new BadgeDetailView(catalog.view(badge, null), false, null, null, null, condition, relatedPlace,
                    relatedCity, true);
        }
        EarnedRow earned = null;
        String shownMonth = null;
        if (badge.isMonthly()) {
            earned = month != null ? repository.earned(target, badgeId, month).orElse(null)
                    : repository.latestMonthly(target, badgeId).orElse(null);
            shownMonth = earned != null ? earned.month() : month;
        } else {
            earned = repository.earned(target, badgeId, null).orElse(null);
        }
        BadgeMetrics metrics = new BadgeMetrics(repository, target, appZone.getId());
        return new BadgeDetailView(catalog.view(badge, shownMonth), earned != null,
                earned == null ? null : earned.earnedAt(), shownMonth, progress(badge, earned != null, metrics), condition,
                relatedPlace, relatedCity, false);
    }

    /** The condition as data plus one sentence (BDG-8); the rule values come from the badge row. */
    private BadgeConditionView condition(BadgeDefinition badge, Language language) {
        BadgeRule rule = badge.rule();
        int provinces = rule.type() == BadgeRuleType.ALL_TR_PROVINCES ? repository.provinceCount() : 0;
        List<CategoryView> categories = List.of();
        if (rule.type() == BadgeRuleType.CATEGORY_DISTINCT_PLACES) {
            List<CategoryView> all = places.categories();
            categories = rule.categories().stream()
                    .map(code -> all.stream().filter(c -> c.code() == code).findFirst().orElse(null))
                    .filter(java.util.Objects::nonNull).toList();
        }
        Integer target = switch (rule.type()) {
            case LANDMARK_ZONE, CITY_VISIT, MONTHLY_RANK -> null;
            case FIRST_CHECKIN -> 1;
            case ALL_TR_PROVINCES -> provinces;
            default -> rule.count();
        };
        boolean window = rule.type() == BadgeRuleType.NIGHT_CHECKINS;
        return new BadgeConditionView(rule.type(), target, window ? rule.fromHour() : null, window ? rule.toHour() : null,
                categories, BadgeTexts.condition(badge, language, provinces, categories.stream().map(CategoryView::name).toList()));
    }

    private PlaceView relatedPlace(UUID viewerId, BadgeDefinition badge) {
        if (badge.rule().type() != BadgeRuleType.LANDMARK_ZONE) {
            return null;
        }
        return places.seedPlaceId(badge.code()).map(id -> places.views(viewerId, List.of(id)).get(id)).orElse(null);
    }

    private com.gezgin.place.ExploreViews.CityView relatedCity(BadgeDefinition badge) {
        BadgeRule rule = badge.rule();
        if (rule.type() != BadgeRuleType.CITY_VISIT) {
            return null;
        }
        String key = rule.provinceCode() != null && !rule.provinceCode().isBlank() ? rule.provinceCode()
                : rule.countryCode().toUpperCase(java.util.Locale.ROOT) + ":" + rule.adminArea().strip();
        return places.city(key).orElse(null);
    }

    /** BR-7.6: {@code current} of {@code target}, never above the target; the target of an earned badge is reached. */
    private static BadgeProgressView progress(BadgeDefinition badge, boolean earned, BadgeMetrics metrics) {
        int target = metrics.target(badge.rule());
        if (earned) {
            return new BadgeProgressView(target, target);
        }
        return new BadgeProgressView(Math.max(0, Math.min(metrics.current(badge.rule()), target)), target);
    }

    // ---- the catalog views other types embed ---------------------------------------------------

    /** The summaries of the badges with these ids, in the order given (the badges of a check-in result). */
    List<BadgeView> summaries(List<UUID> ids) {
        return ids.isEmpty() ? List.of() : catalog().views(ids);
    }

    private static UUID requireId(String raw, String field) {
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ValidationFailedException(field, "Format");
        }
    }
}

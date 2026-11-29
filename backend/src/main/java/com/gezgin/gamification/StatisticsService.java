package com.gezgin.gamification;

import com.gezgin.checkin.VisitMapDirectory;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.gamification.GamificationViews.CategoryCountView;
import com.gezgin.gamification.GamificationViews.MostVisitedCityView;
import com.gezgin.gamification.GamificationViews.MostVisitedPlaceView;
import com.gezgin.gamification.GamificationViews.ProvinceProgressView;
import com.gezgin.gamification.GamificationViews.UserStatisticsView;
import com.gezgin.gamification.StatisticsRepository.Counters;
import com.gezgin.gamification.StatisticsRepository.PlaceVisits;
import com.gezgin.place.PlaceDirectory;
import com.gezgin.place.PlaceViews.CategoryView;
import com.gezgin.place.PlaceViews.PlaceView;
import com.gezgin.profile.ProfileDirectory;
import com.gezgin.profile.ProfileViews.UserView;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The statistics of a user (PRD section 24, BR-21). Statistics are content of the subject user (BR-12.7): the subject is looked up
 * through {@link ProfileDirectory}, which asks the single visibility policy (BR-12.8), and nothing of the user's state is read when
 * that says the content is hidden (the answer is then null, never an error). All figures come from one read-only snapshot
 * ({@code REPEATABLE READ}), so they never contradict each other. They describe travel: every non-deleted check-in counts, also a
 * non-scoring or flagged one (the same set as the profile counters, BR-21.2); rewards use scoring-eligible check-ins only.
 */
@Service
class StatisticsService {

    private final StatisticsRepository repository;
    private final VisitMapDirectory visitMap;
    private final BadgeRepository badges;
    private final ProfileDirectory profiles;
    private final PlaceDirectory places;
    private final PointLedger ledger;
    private final Clock clock;
    private final ZoneId appZone;

    StatisticsService(StatisticsRepository repository, VisitMapDirectory visitMap, BadgeRepository badges,
            ProfileDirectory profiles, PlaceDirectory places, PointLedger ledger, Clock clock, ZoneId appZoneId) {
        this.repository = repository;
        this.visitMap = visitMap;
        this.badges = badges;
        this.profiles = profiles;
        this.places = places;
        this.ledger = ledger;
        this.clock = clock;
        this.appZone = appZoneId;
    }

    /** The statistics of {@code userIdText} for the viewer: {@code NOT_FOUND} when the user does not exist for the viewer, null when hidden. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    UserStatisticsView statistics(UUID viewerId, String userIdText) {
        UUID target = requireId(userIdText);
        UserView user = profiles.user(viewerId, target).orElseThrow(() -> new NotFoundException("No such user"));
        if (!viewerId.equals(target) && !user.visibility().canSeeContent()) {
            return null;
        }
        Counters counters = repository.counters(target);
        String month = ledger.monthOf(clock.instant());
        MostVisitedPlaceView place = repository.mostVisitedPlace(target).map(v -> mostVisitedPlace(viewerId, v)).orElse(null);
        MostVisitedCityView city = visitMap.mostVisitedCity(target)
                .map(c -> new MostVisitedCityView(c.key(), c.name(), c.provinceCode(), c.countryCode(), c.visitCount()))
                .orElse(null);
        Map<com.gezgin.place.PlaceCategoryCode, CategoryView> categories = places.categories().stream().collect(Collectors.toMap(CategoryView::code, Function.identity()));
        List<CategoryCountView> distribution = repository.categories(target).stream()
                .map(c -> new CategoryCountView(categories.get(c.category()), c.placesCount())).toList();
        List<String> codes = repository.visitedProvinceCodes(target);
        return new UserStatisticsView(counters.checkIns(), counters.uniquePlaces(), counters.cities(), counters.countries(),
                counters.totalPoints(), repository.monthlyPoints(target, month), month, counters.badges(), counters.challenges(),
                place, city, repository.longestStreak(target, appZone.getId()), distribution,
                new ProvinceProgressView(codes.size(), badges.provinceCount(), codes));
    }

    private MostVisitedPlaceView mostVisitedPlace(UUID viewerId, PlaceVisits visits) {
        PlaceView view = places.views(viewerId, List.of(visits.placeId())).get(visits.placeId());
        return view == null ? null : new MostVisitedPlaceView(view, visits.visitCount());
    }

    private static UUID requireId(String raw) {
        try {
            return UUID.fromString(raw.strip());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new ValidationFailedException("userId", "Format");
        }
    }
}

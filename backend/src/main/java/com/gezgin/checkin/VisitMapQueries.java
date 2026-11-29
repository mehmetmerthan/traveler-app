package com.gezgin.checkin;

import com.gezgin.checkin.VisitMapRepository.CityRow;
import com.gezgin.checkin.VisitMapRepository.CountryRow;
import com.gezgin.checkin.VisitMapRepository.PlaceRow;
import com.gezgin.common.config.GezginProperties;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.i18n.Language;
import com.gezgin.common.web.ClientRequest;
import com.gezgin.place.PlaceCategoryCode;
import com.gezgin.social.Visibility;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The visit map (PRD section 16, BR-1.3, BR-1.6): visited places, cities and countries of a user. The viewer's own map is
 * always shown; another user's only when {@link CheckInAccess} says their content is visible; hidden gives empty lists and
 * an unknown, blocked or suspended user is NOT_FOUND (API_CONTRACT section 7, D-056). Each call runs a bounded number of
 * statements whatever the size of the map.
 */
@Service
class VisitMapQueries {

    /** One visited place as a map marker. */
    record VisitedPlaceView(String placeId, String name, PlaceCategoryCode category, double latitude, double longitude,
            int visitCount, Instant firstVisitAt, Instant lastVisitAt) {}

    record VisitedCityView(String key, String name, String provinceCode, String countryCode, int placesCount,
            Instant lastVisitAt) {}

    record VisitedCountryView(String countryCode, String name, int placesCount, Instant lastVisitAt) {}

    record VisitedRegionsView(List<VisitedCityView> cities, List<VisitedCountryView> countries) {}

    private final VisitMapRepository repository;
    private final CheckInAccess access;
    private final GezginProperties properties;

    VisitMapQueries(VisitMapRepository repository, CheckInAccess access, GezginProperties properties) {
        this.repository = repository;
        this.access = access;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    List<VisitedPlaceView> places(UUID viewerId, String userId) {
        UUID target = CheckInValidation.requireUuid(userId, "userId");
        if (!mayShow(viewerId, target)) {
            return List.of();
        }
        return repository.places(target).stream()
                .map((PlaceRow row) -> new VisitedPlaceView(row.placeId().toString(), row.name(), row.category(),
                        row.latitude(), row.longitude(), row.visitCount(), row.firstVisitAt(), row.lastVisitAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    VisitedRegionsView regions(UUID viewerId, String userId) {
        UUID target = CheckInValidation.requireUuid(userId, "userId");
        if (!mayShow(viewerId, target)) {
            return new VisitedRegionsView(List.of(), List.of());
        }
        Language language = ClientRequest.preferredLanguage().orElse(properties.defaultLanguage());
        List<VisitedCityView> cities = repository.cities(target).stream()
                .map((CityRow row) -> new VisitedCityView(row.key(), row.name(), row.provinceCode(), row.countryCode(),
                        row.placesCount(), row.lastVisitAt()))
                .toList();
        List<VisitedCountryView> countries = repository.countries(target).stream()
                .map((CountryRow row) -> new VisitedCountryView(row.countryCode(),
                        countryName(row.countryCode(), language), row.placesCount(), row.lastVisitAt()))
                .toList();
        return new VisitedRegionsView(cities, countries);
    }

    /** NOT_FOUND for a user that does not exist for the viewer; otherwise whether the map may be shown. */
    private boolean mayShow(UUID viewerId, UUID target) {
        Visibility decision = access.decision(viewerId, target).orElseThrow(() -> new NotFoundException("No such user"));
        return viewerId.equals(target) || !decision.contentHidden();
    }

    /** The country name from the JDK locale data (CLDR) in the request language; the code itself when there is no name. */
    static String countryName(String countryCode, Language language) {
        Locale display = language == Language.EN ? Locale.ENGLISH : Locale.forLanguageTag("tr");
        String name = new Locale.Builder().setRegion(countryCode).build().getDisplayCountry(display);
        return name == null || name.isBlank() ? countryCode : name;
    }
}

package com.gezgin.place;

import com.gezgin.common.text.TextFolding;
import com.gezgin.place.PlaceProvider.ProviderPlace;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes provider places into the {@code place} table (BR-18.1, BR-18.3, BR-18.6). The rules, in order:
 * <ol>
 *   <li>a place the provider returned before (same provider and external id) is updated in place and stamped
 *       {@code last_synced_at}; a database constraint plus {@code ON CONFLICT} makes a duplicate reference impossible
 *       even under concurrent calls; the fields an administrator
 *       edited ({@code place.admin_fields}, P6-01) keep their value and every other field follows the provider (D-057);</li>
 *   <li>an unknown reference is first compared with the stored places: one within
 *       {@value #DEDUP_RADIUS_METERS} m that has the same folded name is reused and nothing is inserted (BR-18.6);</li>
 *   <li>otherwise the place is inserted.</li>
 * </ol>
 */
@Component
class PlaceStore {

    /** BR-18.6: the distance within which a same-name place counts as the same place. */
    static final int DEDUP_RADIUS_METERS = 150;

    private final JdbcClient jdbc;
    private final PlaceRepository repository;
    private final ProvinceLookup provinces;
    private final Clock clock;

    PlaceStore(JdbcClient jdbc, PlaceRepository repository, ProvinceLookup provinces, Clock clock) {
        this.jdbc = jdbc;
        this.repository = repository;
        this.provinces = provinces;
        this.clock = clock;
    }

    /** Stores the places and returns the stored rows in the same order (a reused row may repeat). */
    @Transactional
    List<PlaceRow> store(List<ProviderPlace> places) {
        List<PlaceRow> rows = new ArrayList<>(places.size());
        for (ProviderPlace place : places) {
            store(place).ifPresent(rows::add);
        }
        return rows;
    }

    @Transactional
    Optional<PlaceRow> store(ProviderPlace place) {
        if (place.storedId() != null) {
            return repository.find(place.storedId());
        }
        if (place.externalId() == null || place.externalId().isBlank() || place.name() == null
                || place.name().isBlank() || place.countryCode() == null || place.countryCode().length() != 2) {
            return Optional.empty();
        }
        String folded = TextFolding.fold(cut(place.name(), 255));
        Optional<PlaceRow> known = repository.findByReference(place.provider(), place.externalId());
        if (known.isEmpty()) {
            List<PlaceRow> same = repository.findSameNameNear(
                    place.latitude(), place.longitude(), DEDUP_RADIUS_METERS, folded);
            if (!same.isEmpty()) {
                return Optional.of(same.get(0));
            }
        }
        UUID id = upsert(place, folded, clock.instant());
        return repository.find(id);
    }

    private UUID upsert(ProviderPlace place, String foldedName, Instant now) {
        String country = place.countryCode().toUpperCase(Locale.ROOT);
        String provinceCode = place.provinceCode();
        if (provinceCode == null && "TR".equals(country)) {
            provinceCode = provinces.codeOf(place.adminArea()).orElse(null);
        }
        String searchText = TextFolding.fold(String.join(" ", nonNull(place.name()), nonNull(place.address()),
                nonNull(place.locality()), nonNull(place.adminArea())));
        return jdbc.sql("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code,
                                   latitude, longitude, address, locality, admin_area, province_code, country_code,
                                   last_synced_at, created_at)
                VALUES (:id, :provider, :externalId, :name, :nameNormalized, :searchText, :category,
                        :latitude, :longitude, :address, :locality, :adminArea, :provinceCode, :country, :now, :now)
                ON CONFLICT (provider, external_id) WHERE external_id IS NOT NULL DO UPDATE SET
                    name = %1$s,
                    name_normalized = %2$s,
                    search_text = left(gezgin_fold(concat_ws(' ', %1$s, %3$s, %4$s, %5$s)), 1200),
                    category_code = %6$s,
                    latitude = %7$s,
                    longitude = %8$s,
                    address = %3$s,
                    locality = %4$s,
                    admin_area = %5$s,
                    province_code = %9$s,
                    country_code = EXCLUDED.country_code,
                    last_synced_at = EXCLUDED.last_synced_at
                RETURNING id""".formatted(keep("name"), keep("name", "name_normalized"), keep("address"), keep("locality"),
                        keep("admin_area"), keep("category_code"), keep("latitude"), keep("longitude"), keep("province_code")))
                .param("id", UUID.randomUUID())
                .param("provider", place.provider())
                .param("externalId", place.externalId())
                .param("name", cut(place.name(), 255))
                .param("nameNormalized", foldedName)
                .param("searchText", cut(searchText, 1200))
                .param("category", place.category().name())
                .param("latitude", place.latitude())
                .param("longitude", place.longitude())
                .param("address", cut(place.address(), 500))
                .param("locality", cut(place.locality(), 120))
                .param("adminArea", cut(place.adminArea(), 120))
                .param("provinceCode", provinceCode)
                .param("country", country)
                .param("now", PlaceRepository.utc(now))
                .query(UUID.class)
                .single();
    }

    /**
     * The value of a column after a refresh: the stored one when an administrator edited the field (it is in
     * {@code place.admin_fields}), otherwise the provider's. Only the edited fields are frozen; every other field keeps following
     * the provider within the refresh window (D-057).
     */
    private static String keep(String field) {
        return keep(field, field);
    }

    private static String keep(String field, String column) {
        return "CASE WHEN '" + field + "' = ANY(place.admin_fields) THEN place." + column + " ELSE EXCLUDED." + column + " END";
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}

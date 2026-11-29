package com.gezgin.checkin;

import com.gezgin.place.PlaceCategoryCode;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Read-only SQL of the visit map. Every query reads {@code user_place_visit} (one row per place with at least one
 * non-deleted valid check-in, D-060) joined with {@code place}, driven by the primary key (user_id, place_id), and returns
 * its whole answer in one statement.
 */
@Repository
class VisitMapRepository {

    record PlaceRow(UUID placeId, String name, PlaceCategoryCode category, double latitude, double longitude,
            int visitCount, Instant firstVisitAt, Instant lastVisitAt) {}

    record CityRow(String key, String name, String provinceCode, String countryCode, int placesCount, Instant lastVisitAt) {}

    record CountryRow(String countryCode, int placesCount, Instant lastVisitAt) {}

    private final JdbcClient jdbc;

    VisitMapRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** One row per visited place, most recently visited first (ties by place id, descending). */
    List<PlaceRow> places(UUID userId) {
        return jdbc.sql("""
                SELECT p.id, p.name, p.category_code, p.latitude, p.longitude, v.visit_count, v.first_visit_at,
                       v.last_visit_at
                FROM user_place_visit v JOIN place p ON p.id = v.place_id
                WHERE v.user_id = :user AND v.visit_count > 0
                ORDER BY v.last_visit_at DESC, p.id DESC""")
                .param("user", userId)
                .query((rs, n) -> new PlaceRow(rs.getObject("id", UUID.class), rs.getString("name"),
                        PlaceCategoryCode.valueOf(rs.getString("category_code")), rs.getDouble("latitude"),
                        rs.getDouble("longitude"), rs.getInt("visit_count"),
                        instant(rs.getObject("first_visit_at", OffsetDateTime.class)),
                        instant(rs.getObject("last_visit_at", OffsetDateTime.class))))
                .list();
    }

    /**
     * The cities (BR-1.3, D-060): a province in Turkey (places without a province count in no city), the first-level
     * administrative area plus country elsewhere, compared case-insensitively (places without an area count in no city).
     * Where the spellings of an area differ, the first in code-point order (collation C) names the city, so the key is stable.
     */
    private static final String CITY_GROUPS = """
            SELECT p.country_code,
                   CASE WHEN p.country_code = 'TR' THEN p.province_code ELSE lower(btrim(p.admin_area)) END AS grp,
                   min(CASE WHEN p.country_code = 'TR' THEN pr.name ELSE btrim(p.admin_area) END COLLATE "C") AS city_name,
                   count(*) AS places_count, sum(v.visit_count) AS visit_sum, max(v.last_visit_at) AS last_visit_at
            FROM user_place_visit v JOIN place p ON p.id = v.place_id
                 LEFT JOIN province pr ON pr.code = p.province_code
            WHERE v.user_id = :user AND v.visit_count > 0
              AND ((p.country_code = 'TR' AND p.province_code IS NOT NULL)
                   OR (p.country_code <> 'TR' AND btrim(p.admin_area) <> ''))
            GROUP BY p.country_code, grp""";

    /**
     * The city with the most check-ins of the user ({@code visit_sum}), from the same groups as {@link #cities}: then the more
     * recent last visit in the city, then the lower key in byte order (collation C). Driven by {@code user_place_visit_pkey}.
     */
    Optional<VisitMapDirectory.MostVisitedCity> mostVisitedCity(UUID userId) {
        return jdbc.sql("SELECT * FROM (" + CITY_GROUPS + """
                ) c
                ORDER BY visit_sum DESC, last_visit_at DESC,
                         (CASE WHEN country_code = 'TR' THEN grp ELSE country_code || ':' || city_name END) COLLATE "C"
                LIMIT 1""")
                .param("user", userId)
                .query((rs, n) -> {
                    String country = rs.getString("country_code");
                    String name = rs.getString("city_name");
                    boolean turkey = "TR".equals(country);
                    return new VisitMapDirectory.MostVisitedCity(turkey ? rs.getString("grp") : country + ":" + name, name,
                            turkey ? rs.getString("grp") : null, country, rs.getInt("visit_sum"));
                })
                .optional();
    }

    List<CityRow> cities(UUID userId) {
        return jdbc.sql(CITY_GROUPS + " ORDER BY last_visit_at DESC, p.country_code, grp")
                .param("user", userId)
                .query((rs, n) -> {
                    String country = rs.getString("country_code");
                    String name = rs.getString("city_name");
                    boolean turkey = "TR".equals(country);
                    return new CityRow(turkey ? rs.getString("grp") : country + ":" + name, name,
                            turkey ? rs.getString("grp") : null, country, rs.getInt("places_count"),
                            instant(rs.getObject("last_visit_at", OffsetDateTime.class)));
                })
                .list();
    }

    List<CountryRow> countries(UUID userId) {
        return jdbc.sql("""
                SELECT p.country_code, count(*) AS places_count, max(v.last_visit_at) AS last_visit_at
                FROM user_place_visit v JOIN place p ON p.id = v.place_id
                WHERE v.user_id = :user AND v.visit_count > 0
                GROUP BY p.country_code
                ORDER BY last_visit_at DESC, p.country_code""")
                .param("user", userId)
                .query((rs, n) -> new CountryRow(rs.getString("country_code"), rs.getInt("places_count"),
                        instant(rs.getObject("last_visit_at", OffsetDateTime.class))))
                .list();
    }

    private static Instant instant(OffsetDateTime value) {
        return value.toInstant();
    }
}

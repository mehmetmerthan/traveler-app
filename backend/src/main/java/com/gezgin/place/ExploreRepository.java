package com.gezgin.place;

import com.gezgin.common.geo.BoundingBox;
import com.gezgin.common.geo.GeoDistance;
import com.gezgin.common.geo.GeoSql;
import com.gezgin.common.graphql.RankCursor;
import com.gezgin.place.ExploreViews.CityPlaceGroup;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * Read-only SQL of explore, city search and the city page (BR-19.3 to BR-19.5). Every place list is ordered by the ascending
 * tuple (rank, folded name, id) and paged with a row-wise keyset comparison, so a page is exact and stable; what "rank" means
 * is decided per list (a distance in meters, the negated number of recent check-ins, or a constant).
 *
 * <p>Three definitions are written once here and used by every query:
 * <ul>
 *   <li>recent check-ins of a place (BR-19.4): scoring-eligible, not deleted, created in the last 30 days, of accounts that are
 *       not suspended; private accounts count too, because only the number leaves the server (BR-13.5);
 *   <li>the landmark zone rule behind {@code Place.grantsBadge} (D-057): the place lies within the zone of an active
 *       {@code LANDMARK_ZONE} badge (D-080, P6-01: the badge row is the single source of a zone, so an admin edit moves the badge
 *       and this rule together); this is the SQL twin of {@link LandmarkZones}, and a test keeps the two in agreement;
 *   <li>freshness (BR-18.3): the same rule as nearby and text search, so a stale provider row is served nowhere.
 * </ul>
 * Recent check-ins are counted for the whole table in one grouped subquery. That scans the check-ins of the last 30 days
 * (index {@code ix_checkin_popular}); if that outgrows what a request can afford, the count moves to a maintained column
 * ({@code place.checkin_count_30d}) without changing any API.
 */
@Repository
class ExploreRepository {

    /** Length of the popularity window, BR-19.4. */
    static final int RECENT_DAYS = 30;

    private static final String RECENT = """
             LEFT JOIN (SELECT c2.place_id, count(*) AS n
                        FROM checkin c2 JOIN user_account u2 ON u2.id = c2.user_id
                        WHERE c2.created_at >= :since AND c2.deleted_at IS NULL AND c2.scoring_eligible
                          AND u2.suspended_at IS NULL
                        GROUP BY c2.place_id) rc ON rc.place_id = p.id
            """;

    /**
     * The zones of the landmarks: the active badges of rule {@code LANDMARK_ZONE} with the position and the radius of their
     * parameters (P6-01: the badge is the single source of a zone, so an administrator edits it in one place).
     */
    static final String ZONE_SOURCE = "badge z WHERE z.active AND z.rule_type = 'LANDMARK_ZONE'";

    /** The centre and the radius of a zone row of {@link #ZONE_SOURCE}. */
    static final String ZONE_COLUMNS = "(z.rule_params->>'lat')::double precision AS zone_lat,"
            + " (z.rule_params->>'lng')::double precision AS zone_lng, (z.rule_params->>'radiusMeters')::integer AS zone_radius";

    /** SQL: the place lies within the zone of a landmark (the SQL twin of {@link LandmarkZones#contains}). */
    static final String GRANTS_BADGE = """
            EXISTS (SELECT 1 FROM badge lm
                    WHERE lm.active AND lm.rule_type = 'LANDMARK_ZONE'
                      AND 2 * %s * asin(least(1.0, sqrt(
                            power(sin(radians(p.latitude - (lm.rule_params->>'lat')::double precision) / 2), 2)
                            + cos(radians((lm.rule_params->>'lat')::double precision)) * cos(radians(p.latitude))
                              * power(sin(radians(p.longitude - (lm.rule_params->>'lng')::double precision) / 2), 2))))
                          <= (lm.rule_params->>'radiusMeters')::integer)"""
            .formatted(GeoDistance.EARTH_RADIUS_METERS);

    private static final String HISTORIC_CATEGORIES =
            "p.category_code IN ('HISTORIC_SITE', 'MUSEUM', 'ANCIENT_CITY', 'MONUMENT', 'PLACE_OF_WORSHIP', 'TOURIST_AREA')";

    /**
     * Every city: the 81 provinces (Turkish places belong to the city of their province, BR-1.3) and one city for each
     * (country, first-level area compared case-insensitively) of the other stored places. The code and name of the latter
     * come from the first spelling in code-point order, exactly as {@code VisitedCity.key} does (D-062).
     */
    private static final String CITIES = """
            SELECT pr.code::text AS code, pr.name AS name, pr.code::text AS province_code, 'TR'::text AS country_code,
                   (SELECT count(*) FROM place p WHERE p.country_code = 'TR' AND p.province_code = pr.code AND %1$s) AS places_count
            FROM province pr
            UNION ALL
            SELECT p.country_code::text || ':' || min(btrim(p.admin_area) COLLATE "C"), min(btrim(p.admin_area) COLLATE "C"),
                   NULL::text, p.country_code::text, count(*)
            FROM place p
            WHERE p.country_code <> 'TR' AND btrim(p.admin_area) <> '' AND %1$s
            GROUP BY p.country_code, lower(btrim(p.admin_area))
            """.formatted(PlaceRepository.FRESH);

    /** A place row with what explore adds to it. */
    record ExploreRow(PlaceRow place, int recentCount, long rank, String sortName) {}

    /** One city of the search and the city page. */
    record CityRow(String code, String name, String provinceCode, String countryCode, int placesCount) {}

    /** One city search hit with its sort tuple. */
    record CityHit(CityRow city, long rank, String key) {}

    /**
     * Where a list lives: the predicate over the place row ({@code innerWhere}), an optional predicate over the computed
     * columns ({@code outerWhere}, alias {@code t}), the rank expression (over {@code t}) and whether the query measures the
     * distance to {@code :lat}, {@code :lng}.
     */
    record Query(String innerWhere, String outerWhere, String rankSql, boolean withDistance) {}

    private final JdbcClient jdbc;

    ExploreRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---- the lists ----------------------------------------------------------------------------

    /** The places inside the nearby radius, nearest (rounded up) first. */
    static Query nearby(BoundingBox box) {
        return new Query(GeoSql.boxPredicate("p.latitude", "p.longitude", box), "t.distance <= :radius",
                "ceil(t.distance)::bigint", true);
    }

    /** The places with check-ins in the window, most first. */
    static Query popular(boolean withDistance) {
        return new Query("rc.n > 0", null, "-t.recent_count::bigint", withDistance);
    }

    /** The places that grant a badge: nearest first with a position, otherwise most recent check-ins first. */
    static Query badgePlaces(boolean withDistance) {
        return new Query(GRANTS_BADGE, null, withDistance ? "ceil(t.distance)::bigint" : "-t.recent_count::bigint",
                withDistance);
    }

    /** One group of one city: landmarks by name, the rest by recent check-ins then name. */
    static Query cityGroup(CityRow city, CityPlaceGroup group) {
        return new Query(cityPredicate(city) + " AND " + groupPredicate(group), null,
                group == CityPlaceGroup.LANDMARKS ? "0::bigint" : "-t.recent_count::bigint", false);
    }

    /**
     * One page (at most {@code limit} rows) of a list, starting after the cursor. Binds {@code :freshAfter}, {@code :since}
     * and, when the query has a distance, {@code :lat} and {@code :lng}; {@code binder} binds whatever the query itself needs.
     */
    List<ExploreRow> list(Query query, Instant freshAfter, Instant now, Double latitude, Double longitude,
            UnaryOperator<StatementSpec> binder, RankCursor after, int limit) {
        String distance = query.withDistance()
                ? ", " + GeoSql.distanceMeters("p.latitude", "p.longitude") + " AS distance" : "";
        StringBuilder sql = new StringBuilder("SELECT * FROM (SELECT t.*, " + query.rankSql()
                + " AS rank_value FROM (SELECT " + PlaceRepository.SELECT
                + ", p.name_normalized AS sort_name, coalesce(rc.n, 0) AS recent_count" + distance
                + PlaceRepository.FROM + RECENT + " WHERE " + PlaceRepository.FRESH + " AND " + query.innerWhere() + ") t");
        if (query.outerWhere() != null) {
            sql.append(" WHERE ").append(query.outerWhere());
        }
        sql.append(") r");
        if (after != null) {
            sql.append(" WHERE (r.rank_value, r.sort_name, r.id) > (:cRank, :cName, :cId)");
        }
        sql.append(" ORDER BY r.rank_value, r.sort_name, r.id LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString())
                .param("freshAfter", PlaceRepository.utc(freshAfter))
                .param("since", PlaceRepository.utc(now.minus(Duration.ofDays(RECENT_DAYS))))
                .param("limit", limit);
        if (query.withDistance()) {
            spec = spec.param("lat", latitude).param("lng", longitude);
        }
        if (after != null) {
            spec = spec.param("cRank", after.rank()).param("cName", after.key()).param("cId", after.tieAsId());
        }
        return binder.apply(spec).query((rs, n) -> new ExploreRow(PlaceRepository.map(rs), rs.getInt("recent_count"),
                rs.getLong("rank_value"), rs.getString("sort_name"))).list();
    }

    // ---- cities -------------------------------------------------------------------------------

    private static String cityPredicate(CityRow city) {
        return city.provinceCode() != null
                ? "p.country_code = 'TR' AND p.province_code = :cityProvince"
                : "p.country_code = :cityCountry AND lower(btrim(p.admin_area)) = :cityArea";
    }

    /** Binds the parameters of the city predicate of {@link #cityGroup} and {@link #groupCounts}. */
    static StatementSpec bindCity(StatementSpec spec, CityRow city) {
        return city.provinceCode() != null
                ? spec.param("cityProvince", city.provinceCode())
                : spec.param("cityCountry", city.countryCode()).param("cityArea", city.name().strip().toLowerCase(Locale.ROOT));
    }

    private static String groupPredicate(CityPlaceGroup group) {
        return switch (group) {
            case LANDMARKS -> GRANTS_BADGE;
            case HISTORIC_TOURIST -> "NOT " + GRANTS_BADGE + " AND " + HISTORIC_CATEGORIES;
            case OTHER -> "NOT " + GRANTS_BADGE + " AND NOT (" + HISTORIC_CATEGORIES + ")";
        };
    }

    /** How many places each group of a city holds; a group without places is absent. */
    Map<CityPlaceGroup, Integer> groupCounts(CityRow city, Instant freshAfter) {
        String sql = "SELECT CASE WHEN " + GRANTS_BADGE + " THEN 'LANDMARKS' WHEN " + HISTORIC_CATEGORIES
                + " THEN 'HISTORIC_TOURIST' ELSE 'OTHER' END AS grp, count(*) AS n FROM place p WHERE "
                + PlaceRepository.FRESH + " AND " + cityPredicate(city) + " GROUP BY grp";
        Map<CityPlaceGroup, Integer> counts = new EnumMap<>(CityPlaceGroup.class);
        bindCity(jdbc.sql(sql).param("freshAfter", PlaceRepository.utc(freshAfter)), city)
                .query((rs, n) -> counts.put(CityPlaceGroup.valueOf(rs.getString("grp")), rs.getInt("n"))).list();
        return counts;
    }

    private static CityRow city(ResultSet rs) throws SQLException {
        return new CityRow(rs.getString("code"), rs.getString("name"), rs.getString("province_code"),
                rs.getString("country_code"), rs.getInt("places_count"));
    }

    /** One page of the cities whose folded name contains the folded text, prefix matches first, then name, then code. */
    List<CityHit> searchCities(String escapedFolded, Instant freshAfter, RankCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT * FROM (SELECT c.*, gezgin_fold(c.name) AS sort_name, CASE WHEN "
                + "gezgin_fold(c.name) LIKE :prefix THEN 0 ELSE 1 END AS rank_value FROM (" + CITIES
                + ") c WHERE gezgin_fold(c.name) LIKE :contains) r");
        if (after != null) {
            sql.append(" WHERE (r.rank_value, r.sort_name, r.code) > (:cRank, :cName, :cCode)");
        }
        sql.append(" ORDER BY r.rank_value, r.sort_name, r.code LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString())
                .param("freshAfter", PlaceRepository.utc(freshAfter))
                .param("prefix", escapedFolded + "%")
                .param("contains", "%" + escapedFolded + "%")
                .param("limit", limit);
        if (after != null) {
            spec = spec.param("cRank", after.rank()).param("cName", after.key()).param("cCode", after.tie());
        }
        return spec.query((rs, n) -> new CityHit(city(rs), rs.getLong("rank_value"), rs.getString("sort_name"))).list();
    }

    /** The city with this key (a province code, or {@code <country>:<area>} in any spelling), or empty when there is none. */
    Optional<CityRow> findCity(String code, Instant freshAfter) {
        String sql = "SELECT * FROM (" + CITIES + ") c WHERE c.code = :code OR (c.province_code IS NULL AND c.country_code"
                + " = :country AND lower(btrim(c.name)) = :area)";
        String country = code.length() >= 2 ? code.substring(0, 2).toUpperCase(Locale.ROOT) : "";
        String area = code.length() > 3 && code.charAt(2) == ':' ? code.substring(3).strip().toLowerCase(Locale.ROOT) : "";
        List<CityRow> rows = jdbc.sql(sql).param("freshAfter", PlaceRepository.utc(freshAfter)).param("code", code)
                .param("country", country).param("area", area).query((rs, n) -> city(rs)).list();
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }
}

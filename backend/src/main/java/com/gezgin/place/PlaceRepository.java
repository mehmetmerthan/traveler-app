package com.gezgin.place;

import com.gezgin.common.geo.BoundingBox;
import com.gezgin.common.geo.GeoSql;
import com.gezgin.common.text.TextFolding;
import com.gezgin.place.LandmarkZones.Zone;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/** SQL access to {@code place}, {@code place_category} and {@code user_place_visit}. */
@Repository
class PlaceRepository {

    /** A row of {@code place_category}. */
    record CategoryRow(PlaceCategoryCode code, String nameTr, String nameEn, String iconKey, boolean active) {}

    /** A row of {@code user_place_visit}. */
    record VisitRow(UUID placeId, int visitCount, Instant firstVisitAt, Instant lastVisitAt) {}

    /** Everything the nearby query needs. {@code freshAfter} hides provider rows that were not synced since then. */
    record NearbyCriteria(double latitude, double longitude, int radiusMeters, int limit, String nameFilter,
            Instant freshAfter) {}

    /** Everything the text query needs. */
    record TextCriteria(String foldedText, Double latitude, Double longitude, int limit, Instant freshAfter) {}

    static final String SELECT = """
            p.id, p.provider, p.external_id, p.name, p.category_code, c.name_tr, c.name_en, c.icon_key,
            c.checkin_radius_m AS category_radius_m, c.radius_class, p.latitude, p.longitude, p.address, p.locality, p.admin_area,
            p.province_code, p.country_code, p.photo_url, p.photo_attribution, p.checkin_radius_m, p.last_synced_at, p.active""";

    static final String FROM = " FROM place p JOIN place_category c ON c.code = p.category_code ";

    /** An active place only; seeded places are always served, a provider row only while its last sync is inside the refresh window (BR-18.3). */
    static final String FRESH = " (p.active AND (p.provider = 'SEED' OR p.last_synced_at >= :freshAfter)) ";

    private static final RowMapper<PlaceRow> ROW = (rs, n) -> map(rs);

    private final JdbcClient jdbc;

    PlaceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    static PlaceRow map(ResultSet rs) throws SQLException {
        OffsetDateTime synced = rs.getObject("last_synced_at", OffsetDateTime.class);
        Double distance = null;
        if (hasColumn(rs, "distance")) {
            double value = rs.getDouble("distance");
            distance = rs.wasNull() ? null : value;
        }
        return new PlaceRow(
                rs.getObject("id", UUID.class),
                rs.getString("provider"),
                rs.getString("external_id"),
                rs.getString("name"),
                PlaceCategoryCode.valueOf(rs.getString("category_code")),
                rs.getString("name_tr"),
                rs.getString("name_en"),
                rs.getString("icon_key"),
                (Integer) rs.getObject("category_radius_m"),
                RadiusClass.valueOf(rs.getString("radius_class")),
                rs.getDouble("latitude"),
                rs.getDouble("longitude"),
                rs.getString("address"),
                rs.getString("locality"),
                rs.getString("admin_area"),
                rs.getString("province_code"),
                rs.getString("country_code"),
                rs.getString("photo_url"),
                rs.getString("photo_attribution"),
                (Integer) rs.getObject("checkin_radius_m"),
                synced == null ? null : synced.toInstant(),
                rs.getBoolean("active"),
                distance);
    }

    private static boolean hasColumn(ResultSet rs, String label) throws SQLException {
        var meta = rs.getMetaData();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            if (label.equalsIgnoreCase(meta.getColumnLabel(i))) {
                return true;
            }
        }
        return false;
    }

    static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** Every category in catalog order; an inactive one is left out of the pickers only when {@code activeOnly} (P6-01). */
    List<CategoryRow> categories(boolean activeOnly) {
        return jdbc.sql("SELECT code, name_tr, name_en, icon_key, active FROM place_category"
                + (activeOnly ? " WHERE active" : "") + " ORDER BY sort_order")
                .query((rs, n) -> new CategoryRow(PlaceCategoryCode.valueOf(rs.getString("code")),
                        rs.getString("name_tr"), rs.getString("name_en"), rs.getString("icon_key"),
                        rs.getBoolean("active")))
                .list();
    }

    Optional<PlaceRow> find(UUID id) {
        return jdbc.sql("SELECT " + SELECT + FROM + "WHERE p.id = :id").param("id", id).query(ROW).optional();
    }

    /** The place when it is active: what a new check-in may use (an inactive place stays in history only, P6-01). */
    Optional<PlaceRow> findActive(UUID id) {
        return jdbc.sql("SELECT " + SELECT + FROM + "WHERE p.id = :id AND p.active").param("id", id).query(ROW).optional();
    }

    /** The stored places with these ids, in no particular order. */
    List<PlaceRow> findAll(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT " + SELECT + FROM + "WHERE p.id IN (:ids)").param("ids", new ArrayList<>(ids))
                .query(ROW).list();
    }

    Optional<PlaceRow> findByReference(String provider, String externalId) {
        return jdbc.sql("SELECT " + SELECT + FROM + "WHERE p.provider = :provider AND p.external_id = :externalId")
                .param("provider", provider).param("externalId", externalId).query(ROW).optional();
    }

    /** Places within {@code radiusMeters} that carry exactly this folded name (BR-18.6), nearest first. */
    List<PlaceRow> findSameNameNear(double latitude, double longitude, int radiusMeters, String foldedName) {
        BoundingBox box = BoundingBox.around(latitude, longitude, radiusMeters);
        String distance = GeoSql.distanceMeters("p.latitude", "p.longitude");
        StatementSpec spec = jdbc.sql("SELECT * FROM (SELECT " + SELECT + ", " + distance + " AS distance " + FROM
                + "WHERE " + GeoSql.boxPredicate("p.latitude", "p.longitude", box)
                + " AND p.name_normalized = :name) t WHERE distance <= :radius ORDER BY distance, id");
        return bindBox(spec, latitude, longitude, box).param("name", foldedName).param("radius", radiusMeters)
                .query(ROW).list();
    }

    /** Places inside the radius, nearest first, with the exact distance filled in. */
    List<PlaceRow> nearby(NearbyCriteria criteria) {
        BoundingBox box = BoundingBox.around(criteria.latitude(), criteria.longitude(), criteria.radiusMeters());
        String distance = GeoSql.distanceMeters("p.latitude", "p.longitude");
        StringBuilder sql = new StringBuilder("SELECT * FROM (SELECT " + SELECT + ", " + distance + " AS distance "
                + FROM + "WHERE " + GeoSql.boxPredicate("p.latitude", "p.longitude", box) + " AND " + FRESH);
        if (criteria.nameFilter() != null) {
            sql.append(" AND p.name_normalized LIKE :nameLike");
        }
        sql.append(") t WHERE distance <= :radius ORDER BY distance, id LIMIT :limit");
        StatementSpec spec = bindBox(jdbc.sql(sql.toString()), criteria.latitude(), criteria.longitude(), box)
                .param("radius", criteria.radiusMeters())
                .param("limit", criteria.limit())
                .param("freshAfter", utc(criteria.freshAfter()));
        if (criteria.nameFilter() != null) {
            spec = spec.param("nameLike", "%" + TextFolding.escapeLike(criteria.nameFilter()) + "%");
        }
        return spec.query(ROW).list();
    }

    /** Every folded word must occur in the search text; name prefix matches first, then name matches, then the rest. */
    List<PlaceRow> search(TextCriteria criteria) {
        boolean near = criteria.latitude() != null && criteria.longitude() != null;
        String[] words = criteria.foldedText().split(" ");
        StringBuilder where = new StringBuilder("WHERE " + FRESH);
        for (int i = 0; i < words.length; i++) {
            where.append(" AND p.search_text LIKE :word").append(i);
        }
        String distance = near ? GeoSql.distanceMeters("p.latitude", "p.longitude") : "NULL::double precision";
        String sql = "SELECT * FROM (SELECT " + SELECT + ", " + distance + " AS distance, CASE"
                + " WHEN p.name_normalized LIKE :prefix THEN 0 WHEN p.name_normalized LIKE :contains THEN 1 ELSE 2 END"
                + " AS match_rank" + FROM + where + ") t ORDER BY match_rank, " + (near ? "distance, " : "")
                + "name, id LIMIT :limit";
        StatementSpec spec = jdbc.sql(sql)
                .param("freshAfter", utc(criteria.freshAfter()))
                .param("prefix", TextFolding.escapeLike(criteria.foldedText()) + "%")
                .param("contains", "%" + TextFolding.escapeLike(criteria.foldedText()) + "%")
                .param("limit", criteria.limit());
        for (int i = 0; i < words.length; i++) {
            spec = spec.param("word" + i, "%" + TextFolding.escapeLike(words[i]) + "%");
        }
        if (near) {
            spec = spec.param("lat", criteria.latitude()).param("lng", criteria.longitude());
        }
        return spec.query(ROW).list();
    }

    static StatementSpec bindBox(StatementSpec spec, double latitude, double longitude, BoundingBox box) {
        return spec.param("lat", latitude).param("lng", longitude)
                .param("minLat", box.minLatitude()).param("maxLat", box.maxLatitude())
                .param("minLng", box.minLongitude()).param("maxLng", box.maxLongitude());
    }

    /**
     * The landmark zones: the {@code LANDMARK_ZONE} rule of every active badge (D-080, P6-01). The badge row is the single
     * source of a zone, so an administrator's zone edit moves the badge and {@code Place.grantsBadge} together.
     */
    List<Zone> landmarkZones() {
        return jdbc.sql("SELECT " + ExploreRepository.ZONE_COLUMNS + " FROM " + ExploreRepository.ZONE_SOURCE)
                .query((rs, n) -> new Zone(rs.getDouble("zone_lat"), rs.getDouble("zone_lng"), rs.getInt("zone_radius")))
                .list();
    }

    Map<UUID, VisitRow> visits(UUID userId, Collection<UUID> placeIds) {
        if (placeIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, VisitRow> result = new HashMap<>();
        List<VisitRow> rows = jdbc.sql("""
                SELECT place_id, visit_count, first_visit_at, last_visit_at FROM user_place_visit
                WHERE user_id = :userId AND place_id IN (:ids)""")
                .param("userId", userId).param("ids", new ArrayList<>(placeIds))
                .query((rs, n) -> new VisitRow(rs.getObject("place_id", UUID.class), rs.getInt("visit_count"),
                        rs.getObject("first_visit_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("last_visit_at", OffsetDateTime.class).toInstant()))
                .list();
        rows.forEach(row -> result.put(row.placeId(), row));
        return result;
    }
}

package com.gezgin.place;

import com.gezgin.common.admin.AdminChange;
import com.gezgin.common.error.NotFoundException;
import com.gezgin.common.error.ValidationFailedException;
import com.gezgin.common.error.ValidationFailedException.FieldViolation;
import com.gezgin.common.graphql.TimeIdCursor;
import com.gezgin.common.settings.RuntimeSettings;
import com.gezgin.common.settings.Settings;
import com.gezgin.common.text.TextFolding;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The admin face of places and categories (BR-20.3, ADM-5). The caller (the admin module) checks the role and writes the audit row.
 *
 * <p><b>Places.</b> An administrator can correct a place's name, address, category, coordinates, locality, province or area, and
 * hide it ({@code active}). Decision (D-057 and the policy of storing only what the provider's terms allow): the edit is kept when
 * the provider is read again. Any change of a field the provider also supplies sets {@code place.admin_edited}, and from then on a
 * refresh of that row (PlaceStore) updates only {@code last_synced_at}, so the edit survives; {@code active} is never touched by
 * a refresh. An inactive place is left out of nearby search, text search and explore, and no new check-in can be created at it;
 * its existing check-ins and visits stay and still name it. The landmark zones of badges are not place fields (D-080): they are
 * edited with the badge.
 *
 * <p><b>Categories.</b> The sixteen codes are a closed set (the {@code PlaceCategory} enum is part of the mobile contract and of
 * badge and challenge rules), so no category can be created or deleted here; names in both languages, the icon key and the active
 * flag can change. An inactive category stays on the places that have it and in badge conditions, and is left out of the
 * category list of the pickers.
 */
@Service
public class PlaceAdmin {

    /** A place as the admin API shows it. */
    public record PlaceRowView(UUID id, String provider, String externalId, String name, PlaceCategoryCode category,
            double latitude, double longitude, String address, String locality, String adminArea, String provinceCode,
            String countryCode, boolean active, boolean adminEdited, Instant lastSyncedAt, Instant createdAt) {}

    /** A page of places. */
    public record PlacePage(List<PlaceRowView> rows, boolean hasNext) {}

    /** {@code AdminUpdatePlaceInput}: a null field stays; an empty text clears a nullable column. */
    public record UpdatePlaceInput(UUID id, String name, PlaceCategoryCode category, Double latitude, Double longitude,
            String address, String locality, String adminArea, String provinceCode, Boolean active) {}

    /** A category as the admin API shows it. */
    public record CategoryRowView(PlaceCategoryCode code, String nameTr, String nameEn, String iconKey, boolean active,
            Integer checkInRadiusMeters, int sortOrder, long placeCount) {}

    /** {@code AdminUpdatePlaceCategoryInput}: a null field stays. */
    public record UpdateCategoryInput(PlaceCategoryCode code, String nameTr, String nameEn, String iconKey, Boolean active) {}

    private static final Pattern ICON_KEY = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final Pattern PROVINCE = Pattern.compile("^[0-9]{2}$");

    private static final String SELECT = """
            SELECT p.id, p.provider, p.external_id, p.name, p.category_code, p.latitude, p.longitude, p.address, p.locality,
                   p.admin_area, p.province_code, p.country_code, p.active, p.admin_edited, p.last_synced_at, p.created_at
            FROM place p""";

    private static final RowMapper<PlaceRowView> ROW = PlaceAdmin::row;

    private final JdbcClient jdbc;
    private final RuntimeSettings settings;

    PlaceAdmin(JdbcClient jdbc, RuntimeSettings settings) {
        this.settings = settings;
        this.jdbc = jdbc;
    }

    private static PlaceRowView row(ResultSet rs, int n) throws SQLException {
        OffsetDateTime synced = rs.getObject("last_synced_at", OffsetDateTime.class);
        return new PlaceRowView(rs.getObject("id", UUID.class), rs.getString("provider"), rs.getString("external_id"),
                rs.getString("name"), PlaceCategoryCode.valueOf(rs.getString("category_code")), rs.getDouble("latitude"),
                rs.getDouble("longitude"), rs.getString("address"), rs.getString("locality"), rs.getString("admin_area"),
                rs.getString("province_code"), rs.getString("country_code"), rs.getBoolean("active"),
                rs.getBoolean("admin_edited"), synced == null ? null : synced.toInstant(),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /** The places, newest first; {@code search} matches the folded name and address text, {@code active} filters when given. */
    @Transactional(readOnly = true)
    public PlacePage list(String search, Boolean active, TimeIdCursor after, int limit) {
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        String term = search == null ? "" : TextFolding.fold(search);
        if (!term.isEmpty()) {
            where.append(" AND p.search_text LIKE :like");
        }
        if (active != null) {
            where.append(active ? " AND p.active" : " AND NOT p.active");
        }
        if (after != null) {
            where.append(" AND (p.created_at, p.id) < (:afterTime, :afterId)");
        }
        StatementSpec spec = jdbc.sql(SELECT + where + " ORDER BY p.created_at DESC, p.id DESC LIMIT :limit")
                .param("limit", limit + 1);
        if (!term.isEmpty()) {
            spec = spec.param("like", "%" + TextFolding.escapeLike(term) + "%");
        }
        if (after != null) {
            spec = spec.param("afterTime", utc(after.time())).param("afterId", after.id());
        }
        List<PlaceRowView> rows = new ArrayList<>(spec.query(ROW).list());
        boolean hasNext = rows.size() > limit;
        return new PlacePage(hasNext ? rows.subList(0, limit) : rows, hasNext);
    }

    /**
     * Edits a place.
     *
     * @throws NotFoundException for an unknown place
     * @throws ValidationFailedException with the offending fields
     */
    @Transactional
    public AdminChange<PlaceRowView> update(UpdatePlaceInput input) {
        UUID id = input.id() == null ? new UUID(0, 0) : input.id();
        PlaceRowView current = jdbc.sql(SELECT + " WHERE p.id = :id FOR UPDATE OF p").param("id", id).query(ROW).optional()
                .orElseThrow(() -> new NotFoundException("No such place"));
        List<FieldViolation> violations = new ArrayList<>();
        String name = input.name() == null ? current.name() : required(input.name(), "name", 255, violations);
        String address = input.address() == null ? current.address() : optional(input.address(), "address", 500, violations);
        String locality = input.locality() == null ? current.locality()
                : optional(input.locality(), "locality", 120, violations);
        String adminArea = input.adminArea() == null ? current.adminArea()
                : optional(input.adminArea(), "adminArea", 120, violations);
        String province = current.provinceCode();
        if (input.provinceCode() != null) {
            province = input.provinceCode().strip().isEmpty() ? null : input.provinceCode().strip();
            if (province != null && (!PROVINCE.matcher(province).matches() || !provinceExists(province))) {
                violations.add(new FieldViolation("provinceCode", "Unknown"));
            }
        }
        double latitude = input.latitude() == null ? current.latitude() : input.latitude();
        double longitude = input.longitude() == null ? current.longitude() : input.longitude();
        if (!(latitude >= -90 && latitude <= 90)) {
            violations.add(new FieldViolation("latitude", "Range"));
        }
        if (!(longitude >= -180 && longitude <= 180)) {
            violations.add(new FieldViolation("longitude", "Range"));
        }
        PlaceCategoryCode category = input.category() == null ? current.category() : input.category();
        boolean active = input.active() == null ? current.active() : input.active();
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        java.util.List<String> changed = new ArrayList<>();
        if (!name.equals(current.name())) {
            changed.add("name");
        }
        if (category != current.category()) {
            changed.add("category_code");
        }
        if (latitude != current.latitude()) {
            changed.add("latitude");
        }
        if (longitude != current.longitude()) {
            changed.add("longitude");
        }
        if (!java.util.Objects.equals(address, current.address())) {
            changed.add("address");
        }
        if (!java.util.Objects.equals(locality, current.locality())) {
            changed.add("locality");
        }
        if (!java.util.Objects.equals(adminArea, current.adminArea())) {
            changed.add("admin_area");
        }
        if (!java.util.Objects.equals(province, current.provinceCode())) {
            changed.add("province_code");
        }
        String folded = TextFolding.fold(cut(name, 255));
        String searchText = TextFolding.fold(String.join(" ", name, nonNull(address), nonNull(locality), nonNull(adminArea)));
        // admin_fields: the union of what was edited before and now; admin_edited is true when it is not empty.
        jdbc.sql("""
                UPDATE place SET name = :name, name_normalized = :folded, search_text = :search, category_code = :category,
                       latitude = :lat, longitude = :lng, address = :address, locality = :locality, admin_area = :area,
                       province_code = :province, active = :active,
                       admin_fields = ARRAY(SELECT DISTINCT f FROM unnest(admin_fields || string_to_array(:changed, ',')) AS f
                                             ORDER BY f),
                       admin_edited = admin_edited OR :changed <> ''
                 WHERE id = :id""")
                .param("id", id).param("name", name).param("folded", folded).param("search", cut(searchText, 1200))
                .param("category", category.name()).param("lat", latitude).param("lng", longitude)
                .param("address", address).param("locality", locality).param("area", adminArea)
                .param("province", province).param("active", active).param("changed", String.join(",", changed)).update();
        PlaceRowView after = jdbc.sql(SELECT + " WHERE p.id = :id").param("id", id).query(ROW).single();
        return AdminChange.update(id, null, snapshot(current), snapshot(after), after);
    }

    private boolean provinceExists(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM province WHERE code = :code)").param("code", code)
                .query(Boolean.class).single();
    }

    private static Map<String, Object> snapshot(PlaceRowView row) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("name", row.name());
        snapshot.put("category", row.category().name());
        snapshot.put("latitude", row.latitude());
        snapshot.put("longitude", row.longitude());
        snapshot.put("address", row.address());
        snapshot.put("locality", row.locality());
        snapshot.put("adminArea", row.adminArea());
        snapshot.put("provinceCode", row.provinceCode());
        snapshot.put("active", row.active());
        return snapshot;
    }

    // ---- categories ---------------------------------------------------------------------------

    /** Every category in catalog order, with the number of places that have it. */
    @Transactional(readOnly = true)
    public List<CategoryRowView> categories() {
        return jdbc.sql("""
                SELECT c.code, c.name_tr, c.name_en, c.icon_key, c.active, c.checkin_radius_m, c.radius_class, c.sort_order,
                       (SELECT count(*) FROM place p WHERE p.category_code = c.code) AS place_count
                FROM place_category c ORDER BY c.sort_order""")
                .query(this::category).list();
    }

    private CategoryRowView category(ResultSet rs, int n) throws SQLException {
        return new CategoryRowView(PlaceCategoryCode.valueOf(rs.getString("code")), rs.getString("name_tr"),
                rs.getString("name_en"), rs.getString("icon_key"), rs.getBoolean("active"),
                EffectiveRadius.resolve(null, (Integer) rs.getObject("checkin_radius_m"),
                        RadiusClass.valueOf(rs.getString("radius_class")),
                        settings.get(Settings.CHECKIN_DEFAULT_RADIUS_METERS),
                        settings.get(Settings.CHECKIN_WIDE_AREA_RADIUS_METERS)),
                rs.getInt("sort_order"), rs.getLong("place_count"));
    }

    /**
     * Edits the names, the icon key or the active flag of a category.
     *
     * @throws ValidationFailedException with the offending fields (names 1 to 80 characters, an icon key of lower case words
     *     joined by hyphens, at most 40 characters)
     */
    @Transactional
    public AdminChange<CategoryRowView> updateCategory(UpdateCategoryInput input) {
        if (input.code() == null) {
            throw new ValidationFailedException("code", "NotNull");
        }
        CategoryRowView current = categories().stream().filter(c -> c.code() == input.code()).findFirst()
                .orElseThrow(() -> new NotFoundException("No such category"));
        List<FieldViolation> violations = new ArrayList<>();
        String nameTr = input.nameTr() == null ? current.nameTr() : required(input.nameTr(), "nameTr", 80, violations);
        String nameEn = input.nameEn() == null ? current.nameEn() : required(input.nameEn(), "nameEn", 80, violations);
        String iconKey = input.iconKey() == null ? current.iconKey() : input.iconKey().strip();
        if (iconKey.length() > 40 || !ICON_KEY.matcher(iconKey).matches()) {
            violations.add(new FieldViolation("iconKey", "Format"));
        }
        boolean active = input.active() == null ? current.active() : input.active();
        if (!violations.isEmpty()) {
            throw new ValidationFailedException(violations);
        }
        jdbc.sql("UPDATE place_category SET name_tr = :tr, name_en = :en, icon_key = :icon, active = :active WHERE code = :code")
                .param("tr", nameTr).param("en", nameEn).param("icon", iconKey).param("active", active)
                .param("code", input.code().name()).update();
        CategoryRowView after = categories().stream().filter(c -> c.code() == input.code()).findFirst().orElseThrow();
        return AdminChange.update(null, input.code().name(), categorySnapshot(current), categorySnapshot(after), after);
    }

    private static Map<String, Object> categorySnapshot(CategoryRowView row) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("nameTr", row.nameTr());
        snapshot.put("nameEn", row.nameEn());
        snapshot.put("iconKey", row.iconKey());
        snapshot.put("active", row.active());
        return snapshot;
    }

    // ---- validation helpers ---------------------------------------------------------------------

    private static String required(String value, String field, int max, List<FieldViolation> violations) {
        String text = value.strip();
        if (text.isEmpty()) {
            violations.add(new FieldViolation(field, "NotBlank"));
        } else if (text.codePointCount(0, text.length()) > max) {
            violations.add(new FieldViolation(field, "Size"));
        }
        return text;
    }

    /** The trimmed text; an empty text clears the column. */
    private static String optional(String value, String field, int max, List<FieldViolation> violations) {
        String text = value.strip();
        if (text.codePointCount(0, text.length()) > max) {
            violations.add(new FieldViolation(field, "Size"));
        }
        return text.isEmpty() ? null : text;
    }

    private static String nonNull(String value) {
        return value == null ? "" : value;
    }

    private static String cut(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}

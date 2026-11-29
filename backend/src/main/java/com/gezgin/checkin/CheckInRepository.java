package com.gezgin.checkin;

import com.gezgin.social.VisibilityPolicy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

/**
 * SQL access to {@code checkin}, {@code checkin_photo}, {@code user_place_visit} (written here, read by the place module)
 * and the counters of {@code user_stats} that the check-in pipeline maintains. Every statement is parameterized.
 */
@Repository
class CheckInRepository {

    /** A row of {@code checkin} without the device audit columns, which no code path reads back. */
    record CheckInRow(
            UUID id,
            UUID userId,
            UUID placeId,
            String caption,
            Instant createdAt,
            Instant editedAt,
            Instant deletedAt,
            boolean scoringEligible,
            NonScoringReason nonScoringReason,
            String awardsJson,
            int likeCount,
            int commentCount) {

        boolean deleted() {
            return deletedAt != null;
        }
    }

    /** What is stored for a new check-in. */
    record NewCheckIn(
            UUID id,
            UUID userId,
            UUID placeId,
            String caption,
            UUID clientRequestId,
            double deviceLatitude,
            double deviceLongitude,
            double deviceAccuracyMeters,
            boolean deviceMocked,
            int distanceMeters,
            boolean scoringEligible,
            NonScoringReason nonScoringReason,
            NonScoringReason moderationFlag,
            int photoCount,
            Instant createdAt) {}

    /** The most recent check-in of a user with the position of its place. */
    record Previous(Instant createdAt, double latitude, double longitude) {}

    /** The visit summary of one (user, place) after a recount. */
    record Visit(int count, Instant firstAt, Instant lastAt) {}

    private static final String COLUMNS = """
            id, user_id, place_id, caption, created_at, edited_at, deleted_at, scoring_eligible, ineligible_reason,
            awards::text AS awards, like_count, comment_count""";

    private static final RowMapper<CheckInRow> ROW = (rs, n) -> new CheckInRow(
            rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class),
            rs.getObject("place_id", UUID.class),
            rs.getString("caption"),
            instant(rs, "created_at"),
            instant(rs, "edited_at"),
            instant(rs, "deleted_at"),
            rs.getBoolean("scoring_eligible"),
            rs.getString("ineligible_reason") == null ? null : NonScoringReason.valueOf(rs.getString("ineligible_reason")),
            rs.getString("awards"),
            rs.getInt("like_count"),
            rs.getInt("comment_count"));

    private final JdbcClient jdbc;

    CheckInRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    // ---- serialization ----------------------------------------------------------------------

    /**
     * Takes the global lock order of everything that changes a user's check-ins: the account row first
     * ({@code FOR NO KEY UPDATE}: it waits for an account deletion, which holds {@code FOR UPDATE}, but not for the
     * {@code FOR KEY SHARE} locks that foreign keys take), then the statistics row, later the check-in row and the media.
     * Account deletion locks the account row first too, so the two can never wait for each other. Every check-in or
     * deletion of one user runs one after the other, so the counters, the visit rows and the first-visit decisions stay
     * right (BR-22.3, BR-22.4).
     *
     * @return false when the account or its statistics row is gone (a deletion won the race)
     */
    boolean lockUser(UUID userId) {
        boolean account = jdbc.sql("SELECT id FROM user_account WHERE id = :id FOR NO KEY UPDATE")
                .param("id", userId).query(UUID.class).optional().isPresent();
        return account && jdbc.sql("SELECT user_id FROM user_stats WHERE user_id = :id FOR UPDATE")
                .param("id", userId).query(UUID.class).optional().isPresent();
    }

    /**
     * Locks the account row of a user who interacts with another user's check-in (a like or a comment): {@code FOR NO KEY
     * UPDATE}, which waits for an account deletion (it holds {@code FOR UPDATE}) before anything else is locked, and
     * serializes one user's own likes and comments (so the spam limits are exact).
     *
     * @return false when the account is gone
     */
    boolean lockAccount(UUID userId) {
        return jdbc.sql("SELECT id FROM user_account WHERE id = :id FOR NO KEY UPDATE")
                .param("id", userId).query(UUID.class).optional().isPresent();
    }

    /**
     * Holds the account row of the owner of a check-in against its deletion until the end of the transaction ({@code FOR KEY
     * SHARE}: it conflicts only with the {@code FOR UPDATE} of an account deletion, so likers of one owner do not wait for
     * each other). A transaction that holds a check-in row lock and then needs the owner's row (a notification row that
     * references it) would otherwise deadlock with the deletion, which holds the row and wants the check-in.
     *
     * @return false when the account is gone
     */
    boolean holdAccount(UUID userId) {
        return jdbc.sql("SELECT id FROM user_account WHERE id = :id FOR KEY SHARE")
                .param("id", userId).query(UUID.class).optional().isPresent();
    }

    // ---- check-ins --------------------------------------------------------------------------

    Optional<CheckInRow> find(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM checkin WHERE id = :id").param("id", id).query(ROW).optional();
    }

    /** The place of each check-in of {@code userId} among {@code ids}, deleted ones included (one statement). */
    Map<UUID, UUID> placeIdsOf(UUID userId, Collection<UUID> ids) {
        Map<UUID, UUID> result = new HashMap<>();
        if (ids.isEmpty()) {
            return result;
        }
        jdbc.sql("SELECT id, place_id FROM checkin WHERE user_id = :user AND id IN (:ids)").param("user", userId)
                .param("ids", new ArrayList<>(ids)).query((rs, n) -> {
                    result.put(rs.getObject("id", UUID.class), rs.getObject("place_id", UUID.class));
                    return null;
                }).list();
        return result;
    }

    /** The check-in row locked until the end of the transaction. */
    Optional<CheckInRow> findForUpdate(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM checkin WHERE id = :id FOR UPDATE")
                .param("id", id).query(ROW).optional();
    }

    Optional<CheckInRow> findByRequest(UUID userId, UUID clientRequestId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM checkin WHERE user_id = :user AND client_request_id = :request")
                .param("user", userId).param("request", clientRequestId).query(ROW).optional();
    }

    void insert(NewCheckIn row) {
        jdbc.sql("""
                INSERT INTO checkin (id, user_id, place_id, caption, client_request_id, device_lat, device_lng,
                                     device_accuracy_m, device_mocked, distance_m, scoring_eligible, ineligible_reason,
                                     moderation_flag, photo_count, created_at)
                VALUES (:id, :user, :place, :caption, :request, :lat, :lng, :accuracy, :mocked, :distance, :eligible,
                        :reason, :flag, :photoCount, :createdAt)
                """)
                .param("id", row.id()).param("user", row.userId()).param("place", row.placeId())
                .param("caption", row.caption()).param("request", row.clientRequestId())
                .param("lat", row.deviceLatitude()).param("lng", row.deviceLongitude())
                .param("accuracy", row.deviceAccuracyMeters()).param("mocked", row.deviceMocked())
                .param("distance", row.distanceMeters()).param("eligible", row.scoringEligible())
                .param("reason", row.nonScoringReason() == null ? null : row.nonScoringReason().name())
                .param("flag", row.moderationFlag() == null ? null : row.moderationFlag().name())
                .param("photoCount", row.photoCount())
                .param("createdAt", utc(row.createdAt())).update();
    }

    void setAwards(UUID id, String json) {
        jdbc.sql("UPDATE checkin SET awards = CAST(:awards AS jsonb) WHERE id = :id")
                .param("awards", json).param("id", id).update();
    }

    void update(UUID id, String caption, Instant editedAt) {
        jdbc.sql("UPDATE checkin SET caption = :caption, edited_at = :editedAt WHERE id = :id")
                .param("caption", caption).param("editedAt", utc(editedAt)).param("id", id).update();
    }

    void softDelete(UUID id, Instant now) {
        jdbc.sql("UPDATE checkin SET deleted_at = :now WHERE id = :id AND deleted_at IS NULL")
                .param("now", utc(now)).param("id", id).update();
    }

    /** Deletes every check-in of the user (account deletion); photos go with them by cascade. */
    int deleteAllOf(UUID userId) {
        return jdbc.sql("DELETE FROM checkin WHERE user_id = :user").param("user", userId).update();
    }

    // ---- rate limits, cooldown, travel (every one of them counts deleted check-ins, BR-6.2) --------------------

    /** Creation times of the user's check-ins after {@code since} (exclusive), oldest first. */
    List<Instant> createdAfter(UUID userId, Instant since) {
        return jdbc.sql("SELECT created_at FROM checkin WHERE user_id = :user AND created_at > :since ORDER BY created_at, id")
                .param("user", userId).param("since", utc(since))
                .query((rs, n) -> instant(rs, "created_at")).list();
    }

    int countSince(UUID userId, Instant since) {
        return jdbc.sql("SELECT count(*) FROM checkin WHERE user_id = :user AND created_at >= :since")
                .param("user", userId).param("since", utc(since)).query(Integer.class).single();
    }

    boolean existsAtPlaceAfter(UUID userId, UUID placeId, Instant since) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM checkin WHERE user_id = :user AND place_id = :place AND created_at > :since)
                """)
                .param("user", userId).param("place", placeId).param("since", utc(since))
                .query(Boolean.class).single();
    }

    Optional<Previous> latest(UUID userId) {
        return jdbc.sql("""
                SELECT c.created_at, p.latitude, p.longitude FROM checkin c JOIN place p ON p.id = c.place_id
                WHERE c.user_id = :user ORDER BY c.created_at DESC, c.id DESC LIMIT 1
                """)
                .param("user", userId)
                .query((rs, n) -> new Previous(instant(rs, "created_at"), rs.getDouble("latitude"), rs.getDouble("longitude")))
                .optional();
    }

    // ---- photos ------------------------------------------------------------------------------

    List<UUID> photoMediaIds(UUID checkInId) {
        return jdbc.sql("SELECT media_id FROM checkin_photo WHERE checkin_id = :id ORDER BY position")
                .param("id", checkInId).query(UUID.class).list();
    }

    /** The check-in a photo (media id) belongs to, when it is attached to one. */
    Optional<UUID> checkInOfPhoto(UUID mediaId) {
        return jdbc.sql("SELECT checkin_id FROM checkin_photo WHERE media_id = :id").param("id", mediaId)
                .query(UUID.class).optional();
    }

    /** The media ids of the photos of several check-ins, each list in the author's order. */
    Map<UUID, List<UUID>> photoMediaIds(Collection<UUID> checkInIds) {
        Map<UUID, List<UUID>> result = new HashMap<>();
        if (checkInIds.isEmpty()) {
            return result;
        }
        jdbc.sql("SELECT checkin_id, media_id FROM checkin_photo WHERE checkin_id IN (:ids) ORDER BY checkin_id, position")
                .param("ids", new ArrayList<>(checkInIds))
                .query((rs, n) -> {
                    result.computeIfAbsent(rs.getObject("checkin_id", UUID.class), k -> new ArrayList<>())
                            .add(rs.getObject("media_id", UUID.class));
                    return null;
                }).list();
        return result;
    }

    void insertPhoto(UUID checkInId, int position, UUID mediaId) {
        jdbc.sql("INSERT INTO checkin_photo (checkin_id, position, media_id) VALUES (:checkin, :position, :media)")
                .param("checkin", checkInId).param("position", position).param("media", mediaId).update();
    }

    void deletePhotos(UUID checkInId) {
        jdbc.sql("DELETE FROM checkin_photo WHERE checkin_id = :id").param("id", checkInId).update();
    }

    // ---- visits and counters ----------------------------------------------------------------------

    /**
     * Counts one more visit of the user at the place (BR-5 step 2).
     *
     * @return the visit count after the change; 1 means the user had not visited the place before
     */
    int addVisit(UUID userId, UUID placeId, Instant at) {
        return jdbc.sql("""
                INSERT INTO user_place_visit (user_id, place_id, visit_count, first_visit_at, last_visit_at)
                VALUES (:user, :place, 1, :at, :at)
                ON CONFLICT (user_id, place_id) DO UPDATE
                SET visit_count = user_place_visit.visit_count + 1,
                    first_visit_at = LEAST(user_place_visit.first_visit_at, EXCLUDED.first_visit_at),
                    last_visit_at = GREATEST(user_place_visit.last_visit_at, EXCLUDED.last_visit_at)
                RETURNING visit_count
                """)
                .param("user", userId).param("place", placeId).param("at", utc(at))
                .query(Integer.class).single();
    }

    /**
     * Recounts the visit of the user at the place from the remaining non-deleted check-ins (BR-6.3): the row is updated,
     * or removed when none remains, so a place without visits has no row.
     *
     * @return the visit after the change, empty when none remains
     */
    Optional<Visit> recountVisit(UUID userId, UUID placeId) {
        Visit remaining = jdbc.sql("""
                SELECT count(*) AS visits, min(created_at) AS first_at, max(created_at) AS last_at
                FROM checkin WHERE user_id = :user AND place_id = :place AND deleted_at IS NULL
                """)
                .param("user", userId).param("place", placeId)
                .query((rs, n) -> new Visit(rs.getInt("visits"), instant(rs, "first_at"), instant(rs, "last_at")))
                .single();
        if (remaining.count() == 0) {
            jdbc.sql("DELETE FROM user_place_visit WHERE user_id = :user AND place_id = :place")
                    .param("user", userId).param("place", placeId).update();
            return Optional.empty();
        }
        jdbc.sql("""
                UPDATE user_place_visit SET visit_count = :count, first_visit_at = :first, last_visit_at = :last
                WHERE user_id = :user AND place_id = :place
                """)
                .param("count", remaining.count()).param("first", utc(remaining.firstAt()))
                .param("last", utc(remaining.lastAt())).param("user", userId).param("place", placeId).update();
        return Optional.of(remaining);
    }

    /**
     * Whether the user has visited another place in the same city (BR-1.3): {@code cityKey} is the plate code (no colon)
     * or {@code CC:Admin area}. The visit rows are exactly the places with a non-deleted valid check-in.
     */
    boolean visitedOtherPlaceInCity(UUID userId, UUID placeId, String cityKey) {
        int colon = cityKey.indexOf(':');
        String sql = """
                SELECT EXISTS (SELECT 1 FROM user_place_visit v JOIN place p ON p.id = v.place_id
                               WHERE v.user_id = :user AND v.place_id <> :place AND\s""";
        StatementSpec spec;
        if (colon < 0) {
            spec = jdbc.sql(sql + "p.country_code = 'TR' AND p.province_code = :code)").param("code", cityKey);
        } else {
            spec = jdbc.sql(sql + "p.country_code = :country AND lower(btrim(p.admin_area)) = lower(:area))")
                    .param("country", cityKey.substring(0, colon)).param("area", cityKey.substring(colon + 1));
        }
        return spec.param("user", userId).param("place", placeId).query(Boolean.class).single();
    }

    boolean visitedOtherPlaceInCountry(UUID userId, UUID placeId, String countryCode) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM user_place_visit v JOIN place p ON p.id = v.place_id
                               WHERE v.user_id = :user AND v.place_id <> :place AND p.country_code = :country)
                """)
                .param("user", userId).param("place", placeId).param("country", countryCode)
                .query(Boolean.class).single();
    }

    /** Adds the deltas to the counters of {@code user_stats} (BR-5 step 3, BR-6.7). */
    void adjustStats(UUID userId, int checkIns, int places, int cities, int countries) {
        jdbc.sql("""
                UPDATE user_stats SET checkin_count = checkin_count + :checkIns,
                                      unique_place_count = unique_place_count + :places,
                                      city_count = city_count + :cities,
                                      country_count = country_count + :countries
                WHERE user_id = :user
                """)
                .param("checkIns", checkIns).param("places", places).param("cities", cities)
                .param("countries", countries).param("user", userId).update();
    }

    // ---- likes and comment counters (rows of checkin_like and comment belong to the feed module) ----------------

    /** The ids among {@code checkInIds} that {@code userId} has liked (one statement for a whole page). */
    Set<UUID> likedAmong(UUID userId, Collection<UUID> checkInIds) {
        if (checkInIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.sql("SELECT checkin_id FROM checkin_like WHERE user_id = :user AND checkin_id IN (:ids)")
                .param("user", userId).param("ids", new ArrayList<>(checkInIds)).query(UUID.class).list());
    }

    /** Adds the deltas to the two counters of a check-in; the caller holds its row lock. */
    void adjustCounts(UUID id, int likes, int comments) {
        jdbc.sql("UPDATE checkin SET like_count = like_count + :likes, comment_count = comment_count + :comments WHERE id = :id")
                .param("likes", likes).param("comments", comments).param("id", id).update();
    }

    /**
     * Locks the given check-in rows in ascending id order (the database's own ordering of the uuid, never Java's) and returns
     * the ids that exist and are not owned by {@code exceptOwner}.
     */
    List<UUID> lockOthers(Collection<UUID> ids, UUID exceptOwner) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT id FROM checkin WHERE id IN (:ids) AND user_id <> :owner ORDER BY id FOR UPDATE")
                .param("ids", new ArrayList<>(ids)).param("owner", exceptOwner).query(UUID.class).list();
    }

    // ---- lists -------------------------------------------------------------------------------

    /**
     * One page of the home feed (BR-13.1): non-deleted check-ins of the viewer and of the users the viewer follows, newest
     * first, strictly after the cursor. The authors are filtered with the policy's own SQL predicate (blocked, suspended
     * and unverified authors are left out), so the page is exact and never short because of hidden authors.
     */
    List<CheckInRow> feedPage(UUID viewerId, CheckInCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM checkin c WHERE c.deleted_at IS NULL"
                + " AND c.user_id IN (SELECT :viewer UNION SELECT ff.followee_id FROM user_follow ff WHERE ff.follower_id = :viewer)"
                + " AND ").append(VisibilityPolicy.contentVisibleSql("c.user_id"));
        if (after != null) {
            sql.append(" AND (c.created_at, c.id) < (:afterAt, :afterId)");
        }
        sql.append(" ORDER BY c.created_at DESC, c.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("viewer", viewerId).param("limit", limit);
        if (after != null) {
            spec = spec.param("afterAt", utc(after.createdAt())).param("afterId", after.id());
        }
        return spec.query(ROW).list();
    }

    /**
     * One page of non-deleted check-ins, newest first ({@code created_at desc, id desc}), strictly after the cursor.
     * {@code userId} and {@code placeId} are optional filters. No visibility is applied: callers pass an author they
     * already checked with {@link CheckInAccess}.
     */
    List<CheckInRow> page(UUID userId, UUID placeId, CheckInCursor after, int limit) {
        return page(null, userId, placeId, after, limit);
    }

    /**
     * Like {@link #page(UUID, UUID, CheckInCursor, int)} for check-ins of any author, leaving out the authors whose content
     * {@code viewerId} may not see: the filter is the visibility policy's own SQL predicate, so the page is filled and
     * counted in the database and never short because of hidden authors.
     */
    List<CheckInRow> pageVisibleTo(UUID viewerId, UUID placeId, CheckInCursor after, int limit) {
        return page(viewerId, null, placeId, after, limit);
    }

    private List<CheckInRow> page(UUID viewerId, UUID userId, UUID placeId, CheckInCursor after, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM checkin c WHERE c.deleted_at IS NULL");
        if (viewerId != null) {
            sql.append(" AND ").append(VisibilityPolicy.contentVisibleSql("c.user_id"));
        }
        if (userId != null) {
            sql.append(" AND c.user_id = :user");
        }
        if (placeId != null) {
            sql.append(" AND c.place_id = :place");
        }
        if (after != null) {
            sql.append(" AND (c.created_at, c.id) < (:afterAt, :afterId)");
        }
        sql.append(" ORDER BY c.created_at DESC, c.id DESC LIMIT :limit");
        StatementSpec spec = jdbc.sql(sql.toString()).param("limit", limit);
        if (viewerId != null) {
            spec = spec.param("viewer", viewerId);
        }
        if (userId != null) {
            spec = spec.param("user", userId);
        }
        if (placeId != null) {
            spec = spec.param("place", placeId);
        }
        if (after != null) {
            spec = spec.param("afterAt", utc(after.createdAt())).param("afterId", after.id());
        }
        return spec.query(ROW).list();
    }
}

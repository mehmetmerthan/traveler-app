package com.gezgin.profile;

import com.gezgin.common.i18n.Language;
import com.gezgin.profile.ProfileViews.ProvinceView;
import com.gezgin.profile.ProfileViews.SocialLinkView;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** SQL access to the profile tables ({@code user_profile}, {@code province}, {@code social_link}, {@code user_stats}). */
@Repository
class ProfileRepository {

    /** The joined row behind a {@code User}. */
    record ProfileRow(
            UUID id,
            String username,
            String firstName,
            String lastName,
            String bio,
            UUID avatarMediaId,
            UUID coverMediaId,
            boolean isPrivate,
            ProvinceView hometown,
            int followersCount,
            int followingCount,
            int uniquePlacesCount,
            int checkInsCount,
            int earnedBadgesCount,
            long totalPoints) {}

    /** The media currently attached to the profile. */
    record CurrentMedia(UUID avatarMediaId, UUID coverMediaId) {}

    private static final RowMapper<ProfileRow> PROFILE = (rs, n) -> new ProfileRow(
            rs.getObject("id", UUID.class),
            rs.getString("username"),
            rs.getString("first_name"),
            rs.getString("last_name"),
            rs.getString("bio"),
            rs.getObject("avatar_media_id", UUID.class),
            rs.getObject("cover_media_id", UUID.class),
            rs.getBoolean("is_private"),
            rs.getString("hometown_province_code") == null ? null
                    : new ProvinceView(rs.getString("hometown_province_code"), rs.getString("province_name"),
                            rs.getString("artwork_key")),
            rs.getInt("follower_count"),
            rs.getInt("following_count"),
            rs.getInt("unique_place_count"),
            rs.getInt("checkin_count"),
            rs.getInt("badge_count"),
            rs.getLong("total_points"));

    private static final RowMapper<ProvinceView> PROVINCE = (rs, n) ->
            new ProvinceView(rs.getString("code"), rs.getString("name"), rs.getString("artwork_key"));

    private final JdbcClient jdbc;

    ProfileRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private static OffsetDateTime utc(Instant instant) {
        return OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static final String PROFILE_SELECT = """
            SELECT a.id, a.username, p.first_name, p.last_name, p.bio, p.avatar_media_id, p.cover_media_id,
                   p.is_private, p.hometown_province_code, pr.name AS province_name, pr.artwork_key,
                   s.follower_count, s.following_count, s.unique_place_count, s.checkin_count, s.badge_count,
                   s.total_points
            FROM user_account a
            JOIN user_profile p ON p.user_id = a.id
            JOIN user_stats s ON s.user_id = a.id
            LEFT JOIN province pr ON pr.code = p.hometown_province_code
            """;

    Optional<ProfileRow> find(UUID userId) {
        return jdbc.sql(PROFILE_SELECT + " WHERE a.id = :id").param("id", userId).query(PROFILE).optional();
    }

    /** The rows of many users in one statement (lists, feeds); an unknown id is not in the result. */
    List<ProfileRow> findAll(Collection<UUID> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql(PROFILE_SELECT + " WHERE a.id IN (:ids)").param("ids", userIds).query(PROFILE).list();
    }

    Optional<UUID> findIdByUsername(String normalizedUsername) {
        return jdbc.sql("SELECT id FROM user_account WHERE lower(username) = :username")
                .param("username", normalizedUsername).query(UUID.class).optional();
    }

    /** Locks the profile row until the end of the transaction, so two edits of one profile run one after the other. */
    Optional<CurrentMedia> lockMedia(UUID userId) {
        return jdbc.sql("SELECT avatar_media_id, cover_media_id FROM user_profile WHERE user_id = :id FOR UPDATE")
                .param("id", userId)
                .query((rs, n) -> new CurrentMedia(rs.getObject("avatar_media_id", UUID.class),
                        rs.getObject("cover_media_id", UUID.class)))
                .optional();
    }

    void setNames(UUID userId, String firstName, String lastName, Instant now) {
        jdbc.sql("""
                UPDATE user_profile SET first_name = COALESCE(:first, first_name),
                                        last_name = COALESCE(:last, last_name), updated_at = :now
                WHERE user_id = :id
                """)
                .param("id", userId).param("first", firstName).param("last", lastName).param("now", utc(now)).update();
    }

    void setBio(UUID userId, String bioOrNull, Instant now) {
        jdbc.sql("UPDATE user_profile SET bio = :bio, updated_at = :now WHERE user_id = :id")
                .param("id", userId).param("bio", bioOrNull).param("now", utc(now)).update();
    }

    void setAvatar(UUID userId, UUID mediaIdOrNull, Instant now) {
        jdbc.sql("UPDATE user_profile SET avatar_media_id = :media, updated_at = :now WHERE user_id = :id")
                .param("id", userId).param("media", mediaIdOrNull).param("now", utc(now)).update();
    }

    void setCover(UUID userId, UUID mediaIdOrNull, Instant now) {
        jdbc.sql("UPDATE user_profile SET cover_media_id = :media, updated_at = :now WHERE user_id = :id")
                .param("id", userId).param("media", mediaIdOrNull).param("now", utc(now)).update();
    }

    void setPrivate(UUID userId, boolean isPrivate, Instant now) {
        jdbc.sql("UPDATE user_profile SET is_private = :private, updated_at = :now WHERE user_id = :id")
                .param("id", userId).param("private", isPrivate).param("now", utc(now)).update();
    }

    void setHometown(UUID userId, String provinceCodeOrNull, Instant now) {
        jdbc.sql("UPDATE user_profile SET hometown_province_code = :code, updated_at = :now WHERE user_id = :id")
                .param("id", userId).param("code", provinceCodeOrNull).param("now", utc(now)).update();
    }

    void setLanguage(UUID userId, Language language, Instant now) {
        jdbc.sql("UPDATE user_profile SET language = :language, updated_at = :now WHERE user_id = :id")
                .param("id", userId).param("language", language.name()).param("now", utc(now)).update();
    }

    List<ProvinceView> provinces() {
        return jdbc.sql("SELECT code, name, artwork_key FROM province ORDER BY code").query(PROVINCE).list();
    }

    boolean provinceExists(String code) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM province WHERE code = :code)")
                .param("code", code).query(Boolean.class).single();
    }

    List<SocialLinkView> links(UUID userId) {
        return jdbc.sql("SELECT platform, url FROM social_link WHERE user_id = :id")
                .param("id", userId)
                .query((rs, n) -> new SocialLinkView(SocialPlatform.valueOf(rs.getString("platform")), rs.getString("url")))
                .list().stream().sorted(java.util.Comparator.comparing(link -> link.platform().ordinal())).toList();
    }

    /** The links of several users in one statement, each list in platform order; users without links are absent. */
    java.util.Map<UUID, List<SocialLinkView>> links(Collection<UUID> userIds) {
        java.util.Map<UUID, List<SocialLinkView>> result = new java.util.HashMap<>();
        jdbc.sql("SELECT user_id, platform, url FROM social_link WHERE user_id IN (:ids)")
                .param("ids", userIds)
                .query((rs, n) -> java.util.Map.entry(rs.getObject("user_id", UUID.class),
                        new SocialLinkView(SocialPlatform.valueOf(rs.getString("platform")), rs.getString("url"))))
                .list().forEach(entry -> result.computeIfAbsent(entry.getKey(), k -> new java.util.ArrayList<>())
                        .add(entry.getValue()));
        result.values().forEach(list -> list.sort(java.util.Comparator.comparing(link -> link.platform().ordinal())));
        return result;
    }

    void deleteLinks(UUID userId) {
        jdbc.sql("DELETE FROM social_link WHERE user_id = :id").param("id", userId).update();
    }

    void insertLink(UUID userId, SocialPlatform platform, String url) {
        jdbc.sql("INSERT INTO social_link (id, user_id, platform, url) VALUES (:id, :user, :platform, :url)")
                .param("id", UUID.randomUUID()).param("user", userId).param("platform", platform.name())
                .param("url", url).update();
    }
}

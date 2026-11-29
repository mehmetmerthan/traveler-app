package com.gezgin.common.settings;

import java.util.List;

/**
 * Registry of every runtime setting of BR-2 with its default. A value stored in {@code app_config}
 * overrides the default (ARCHITECTURE section 3.3). Defaults here must equal the BR-2 table;
 * a test checks it.
 */
public final class Settings {

    private Settings() {}

    // Check-in
    public static final SettingKey<Integer> CHECKIN_DEFAULT_RADIUS_METERS =
            SettingKey.integer("checkin.defaultRadiusMeters", 200, 10, 10000);
    public static final SettingKey<Integer> CHECKIN_WIDE_AREA_RADIUS_METERS =
            SettingKey.integer("checkin.wideAreaRadiusMeters", 1000, 10, 50000);
    public static final SettingKey<Integer> CHECKIN_MAX_ACCURACY_METERS =
            SettingKey.integer("checkin.maxAccuracyMeters", 150, 5, 1000);
    public static final SettingKey<Integer> CHECKIN_SAME_PLACE_COOLDOWN_HOURS =
            SettingKey.integer("checkin.samePlaceCooldownHours", 12, 0, 720);
    public static final SettingKey<Integer> CHECKIN_MAX_PER_HOUR =
            SettingKey.integer("checkin.maxPerHour", 10, 0, 1000);
    public static final SettingKey<Integer> CHECKIN_MAX_PER_DAY =
            SettingKey.integer("checkin.maxPerDay", 50, 0, 10000);
    public static final SettingKey<Integer> CHECKIN_MAX_SPEED_KMH =
            SettingKey.integer("checkin.maxSpeedKmh", 900, 50, 5000);
    public static final SettingKey<Integer> CHECKIN_MIN_DISTANCE_FOR_SPEED_CHECK_KM =
            SettingKey.integer("checkin.minDistanceForSpeedCheckKm", 50, 0, 1000);
    public static final SettingKey<Integer> CHECKIN_MAX_PHOTOS =
            SettingKey.integer("checkin.maxPhotos", 5, 0, 10);
    public static final SettingKey<Integer> CHECKIN_CAPTION_MAX_LENGTH =
            SettingKey.integer("checkin.captionMaxLength", 500, 1, 2000);

    // Comments
    public static final SettingKey<Integer> COMMENT_MAX_LENGTH =
            SettingKey.integer("comment.maxLength", 500, 1, 2000);
    public static final SettingKey<Integer> COMMENT_MAX_PER_MINUTE =
            SettingKey.integer("comment.maxPerMinute", 10, 0, 600);

    // Media
    public static final SettingKey<Integer> MEDIA_MAX_UPLOAD_BYTES =
            SettingKey.integer("media.maxUploadBytes", 5_242_880, 10000, 5242880);

    // Authentication
    public static final SettingKey<Integer> AUTH_ACCESS_TOKEN_MINUTES =
            SettingKey.integer("auth.accessTokenMinutes", 15, 1, 1440);
    public static final SettingKey<Integer> AUTH_REFRESH_TOKEN_DAYS =
            SettingKey.integer("auth.refreshTokenDays", 30, 1, 365);
    public static final SettingKey<Integer> AUTH_CODE_TTL_MINUTES =
            SettingKey.integer("auth.codeTtlMinutes", 15, 1, 1440);
    public static final SettingKey<Integer> AUTH_CODE_MAX_ATTEMPTS =
            SettingKey.integer("auth.codeMaxAttempts", 5, 1, 20);
    public static final SettingKey<Integer> AUTH_CODE_RESEND_COOLDOWN_SECONDS =
            SettingKey.integer("auth.codeResendCooldownSeconds", 60, 0, 3600);

    // Leaderboards and places
    public static final SettingKey<Integer> LEADERBOARD_PAGE_SIZE =
            SettingKey.integer("leaderboard.pageSize", 50, 1, 50);
    public static final SettingKey<Integer> PLACES_NEARBY_RADIUS_METERS =
            SettingKey.integer("places.nearbyRadiusMeters", 1000, 50, 50000);
    public static final SettingKey<Integer> PLACES_CACHE_REFRESH_DAYS =
            SettingKey.integer("places.cacheRefreshDays", 30, 1, 30);

    // BR-2 keys added in P4-05 (D-073): the explore preview size (BR-19.4, clamped to 1 to 10) and the per-user report limit
    // (BR-20.1).
    public static final SettingKey<Integer> EXPLORE_PREVIEW_SIZE =
            SettingKey.integer("explore.previewSize", 10, 1, 10);
    public static final SettingKey<Integer> REPORT_MAX_PER_HOUR =
            SettingKey.integer("report.maxPerHour", 10, 0, 1000);

    // BR-2 key added in P6-02 (D-088): follows and requests one user may create in an hour (BR-12.2).
    public static final SettingKey<Integer> FOLLOW_MAX_PER_HOUR =
            SettingKey.integer("follow.maxPerHour", 60, 0, 1000);

    private static final List<SettingKey<?>> ALL = List.of(
            CHECKIN_DEFAULT_RADIUS_METERS, CHECKIN_WIDE_AREA_RADIUS_METERS, CHECKIN_MAX_ACCURACY_METERS,
            CHECKIN_SAME_PLACE_COOLDOWN_HOURS, CHECKIN_MAX_PER_HOUR, CHECKIN_MAX_PER_DAY, CHECKIN_MAX_SPEED_KMH,
            CHECKIN_MIN_DISTANCE_FOR_SPEED_CHECK_KM, CHECKIN_MAX_PHOTOS, CHECKIN_CAPTION_MAX_LENGTH,
            COMMENT_MAX_LENGTH, COMMENT_MAX_PER_MINUTE, MEDIA_MAX_UPLOAD_BYTES,
            AUTH_ACCESS_TOKEN_MINUTES, AUTH_REFRESH_TOKEN_DAYS, AUTH_CODE_TTL_MINUTES, AUTH_CODE_MAX_ATTEMPTS,
            AUTH_CODE_RESEND_COOLDOWN_SECONDS, LEADERBOARD_PAGE_SIZE, PLACES_NEARBY_RADIUS_METERS,
            PLACES_CACHE_REFRESH_DAYS,
            EXPLORE_PREVIEW_SIZE, REPORT_MAX_PER_HOUR, FOLLOW_MAX_PER_HOUR);

    /** Every registered key, in BR-2 order. */
    public static List<SettingKey<?>> all() {
        return ALL;
    }
}

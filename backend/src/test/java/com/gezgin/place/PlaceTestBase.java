package com.gezgin.place;

import com.gezgin.common.text.TextFolding;
import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.IntegrationTestBase;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Shared documents and fixtures of the place integration tests. */
abstract class PlaceTestBase extends IntegrationTestBase {

    /** The Blue Mosque landmark position (SEED_CATALOG 3.1, verified in P3-02). */
    static final double SULTANAHMET_LAT = 41.0054;
    static final double SULTANAHMET_LNG = 28.9768;

    static final String PLACE_FIELDS = """
            id name category { code name iconKey } address locality adminArea provinceCode countryCode
            latitude longitude photo { url attribution } grantsBadge obtainableBadges { id }
            viewerVisitCount viewerFirstVisitAt viewerLastVisitAt""";

    GraphQlResponse nearby(String token, double lat, double lng, String query, Integer limit) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("position", Map.of("latitude", lat, "longitude", lng));
        variables.put("query", query);
        variables.put("limit", limit);
        return graphql("""
                query($position: PositionInput!, $query: String, $limit: Int) {
                  nearbyPlaces(position: $position, query: $query, limit: $limit) {
                    distanceMeters place { %s } } }""".formatted(PLACE_FIELDS), variables, token);
    }

    GraphQlResponse nearby(String token, double lat, double lng) {
        return graphql("""
                query($position: PositionInput!) {
                  nearbyPlaces(position: $position) { distanceMeters place { %s } } }""".formatted(PLACE_FIELDS),
                Map.of("position", Map.of("latitude", lat, "longitude", lng)), token);
    }

    GraphQlResponse search(String token, String text, Double lat, Double lng, Integer limit) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("text", text);
        variables.put("near", lat == null ? null : Map.of("latitude", lat, "longitude", lng));
        variables.put("limit", limit);
        return graphql("""
                query($text: String!, $near: PositionInput, $limit: Int) {
                  searchPlaces(text: $text, near: $near, limit: $limit) { distanceMeters place { %s } } }"""
                .formatted(PLACE_FIELDS), variables, token);
    }

    GraphQlResponse place(String token, String id) {
        return graphql("query($id: ID!) { place(id: $id) { " + PLACE_FIELDS + " } }", Map.of("id", id), token);
    }

    /** A stored provider place (GOOGLE, synced now, category OTHER, Turkey) at the position. */
    UUID insertPlace(String name, double lat, double lng) {
        return insertPlace("GOOGLE", "ref-" + UUID.randomUUID(), name, null, lat, lng, "OTHER", clock.instant());
    }

    UUID insertPlace(String provider, String externalId, String name, String address, double lat, double lng,
            String category, Instant syncedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO place (id, provider, external_id, name, name_normalized, search_text, category_code,
                                   latitude, longitude, address, country_code, last_synced_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'TR', ?, ?)""",
                id, provider, externalId, name, TextFolding.fold(name),
                TextFolding.fold(name + " " + (address == null ? "" : address)), category, lat, lng, address,
                syncedAt == null ? null : OffsetDateTime.ofInstant(syncedAt, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(clock.instant(), ZoneOffset.UTC));
        return id;
    }

    UUID seededPlaceId(String landmarkCode) {
        return jdbc.queryForObject("SELECT id FROM place WHERE provider = 'SEED' AND external_id = ?", UUID.class,
                landmarkCode);
    }
}

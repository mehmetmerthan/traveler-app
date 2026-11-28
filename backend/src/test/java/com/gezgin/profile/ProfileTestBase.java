package com.gezgin.profile;

import com.gezgin.support.GraphQlResponse;
import com.gezgin.support.MediaTestBase;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

/** Shared GraphQL documents and helpers of the profile, settings and media integration tests. */
abstract class ProfileTestBase extends MediaTestBase {

    static final String PHOTO = "{ id url thumbnailUrl width height }";

    static final String USER_FIELDS = """
            id username firstName lastName bio avatar %1$s cover %1$s isPrivate hometown { code name artworkKey }
            followersCount followingCount uniquePlacesCount checkInsCount earnedBadgesCount totalPoints
            socialLinks { platform url } viewerRelationship isContentHidden""".formatted(PHOTO);

    static final String PAYLOAD = "{ user { " + USER_FIELDS + " } account { id username firstName lastName language } }";

    /** Calls a profile mutation whose input type is {@code <Operation with a capital>Input}. */
    GraphQlResponse mutate(String token, String operation, String inputType, Map<String, Object> input) {
        return graphql("mutation($input: " + inputType + "!) { " + operation + "(input: $input) " + PAYLOAD + " }",
                Map.of("input", input), token);
    }

    GraphQlResponse updateProfile(String token, Map<String, Object> input) {
        return mutate(token, "updateProfile", "UpdateProfileInput", input);
    }

    GraphQlResponse userById(String token, UUID id) {
        return graphql("query($id: ID) { user(id: $id) { " + USER_FIELDS + " } }", Map.of("id", id.toString()), token);
    }

    GraphQlResponse userByUsername(String token, String username) {
        return graphql("query($u: String) { user(username: $u) { " + USER_FIELDS + " } }", Map.of("u", username), token);
    }

    GraphQlResponse setPrivacy(String token, boolean isPrivate) {
        return mutate(token, "setProfilePrivacy", "SetProfilePrivacyInput", Map.of("isPrivate", isPrivate));
    }

    GraphQlResponse setHometown(String token, String code) {
        Map<String, Object> input = new java.util.HashMap<>();
        input.put("provinceCode", code);
        return mutate(token, "setHometown", "SetHometownInput", input);
    }

    GraphQlResponse setLinks(String token, java.util.List<Map<String, Object>> links) {
        return mutate(token, "setSocialLinks", "SetSocialLinksInput", Map.of("links", links));
    }

    static Map<String, Object> link(String platform, String url) {
        return Map.of("platform", platform, "url", url);
    }

    /** Uploads a small JPEG as the user and returns its media id. */
    UUID uploadedMedia(TestUser user) {
        Rest upload = uploadJpeg(user.accessToken());
        if (upload.status() != 201) {
            throw new AssertionError("upload failed: " + upload.text());
        }
        return idOf(upload);
    }

    /** Sets the username of a test user (createSignedInUser makes a random handle). */
    void rename(TestUser user, String username) {
        jdbc.update("UPDATE user_account SET username = ? WHERE id = ?", username, user.id());
    }

    void suspend(TestUser user) {
        jdbc.update("UPDATE user_account SET suspended_at = ? WHERE id = ?",
                OffsetDateTime.ofInstant(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC), user.id());
    }
}

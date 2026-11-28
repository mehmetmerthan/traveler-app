package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The profile reads: user(id | username), Account.profile, counts, provinces (PRF-1, OPR-2, BR-12.7, D-052). */
class ProfileReadIT extends ProfileTestBase {

    @Test
    void anOwnProfileIsReadThroughMeAndThroughUserWithTheSameShape_D052() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE user_stats SET follower_count = 3, following_count = 4, unique_place_count = 5,"
                + " checkin_count = 6, badge_count = 7, total_points = 880 WHERE user_id = ?", user.id());
        jdbc.update("UPDATE user_profile SET bio = 'Hello' WHERE user_id = ?", user.id());

        GraphQlResponse byId = userById(user.accessToken(), user.id());
        GraphQlResponse viaMe = graphql("{ me { profile { " + USER_FIELDS + " } } }", user.accessToken());

        assertThat(byId.value("$.errors")).isNull();
        assertThat(viaMe.value("$.errors")).isNull();
        assertThat(viaMe.<Map<String, Object>>path("$.data.me.profile")).isEqualTo(byId.path("$.data.user"));
        assertThat(byId.<String>path("$.data.user.id")).isEqualTo(user.id().toString());
        assertThat(byId.<String>path("$.data.user.firstName")).isEqualTo("Test");
        assertThat(byId.<String>path("$.data.user.bio")).isEqualTo("Hello");
        assertThat(byId.<Boolean>path("$.data.user.isPrivate")).isFalse();
        assertThat(byId.<String>path("$.data.user.viewerRelationship")).isEqualTo("SELF");
        assertThat(byId.<Boolean>path("$.data.user.isContentHidden")).isFalse();
        assertThat(byId.<Integer>path("$.data.user.followersCount")).isEqualTo(3);
        assertThat(byId.<Integer>path("$.data.user.followingCount")).isEqualTo(4);
        assertThat(byId.<Integer>path("$.data.user.uniquePlacesCount")).isEqualTo(5);
        assertThat(byId.<Integer>path("$.data.user.checkInsCount")).isEqualTo(6);
        assertThat(byId.<Integer>path("$.data.user.earnedBadgesCount")).isEqualTo(7);
        assertThat(byId.<Integer>path("$.data.user.totalPoints")).isEqualTo(880);
        assertThat(byId.value("$.data.user.avatar")).isNull();
        assertThat(byId.value("$.data.user.hometown")).isNull();
        assertThat(byId.<List<?>>path("$.data.user.socialLinks")).isEmpty();
    }

    @Test
    void anEmptyBioIsNullInTheApi_D052() {
        TestUser user = createSignedInUser();
        jdbc.update("UPDATE user_profile SET bio = '' WHERE user_id = ?", user.id());

        assertThat(userById(user.accessToken(), user.id()).value("$.data.user.bio")).isNull();
    }

    @Test
    void anotherUserIsFoundByIdOrByUsernameIgnoringCase_BR16_2() {
        TestUser viewer = createSignedInUser();
        TestUser target = createSignedInUser();
        rename(target, "ayse.y_1");

        GraphQlResponse byId = userById(viewer.accessToken(), target.id());
        GraphQlResponse byName = userByUsername(viewer.accessToken(), "Ayse.Y_1");

        assertThat(byId.<String>path("$.data.user.username")).isEqualTo("ayse.y_1");
        assertThat(byId.<String>path("$.data.user.viewerRelationship")).isEqualTo("NONE");
        assertThat(byId.<Boolean>path("$.data.user.isContentHidden")).isFalse();
        assertThat(byName.<Map<String, Object>>path("$.data.user")).isEqualTo(byId.path("$.data.user"));
    }

    @Test
    void exactlyOneOfIdAndUsernameIsRequired_D052() {
        TestUser user = createSignedInUser();

        GraphQlResponse none = graphql("{ user { id } }", user.accessToken());
        GraphQlResponse both = graphql("query($id: ID, $u: String) { user(id: $id, username: $u) { id } }",
                Map.of("id", user.id().toString(), "u", "someone"), user.accessToken());
        GraphQlResponse nulls = graphql("{ user(id: null, username: null) { id } }", user.accessToken());
        GraphQlResponse badId = graphql("{ user(id: \"not-a-uuid\") { id } }", user.accessToken());

        for (GraphQlResponse response : new GraphQlResponse[] {none, both, nulls}) {
            assertThat(response.errorCode()).isEqualTo("VALIDATION_FAILED");
            assertThat(response.<String>path("$.errors[0].extensions.fields[0].field")).isEqualTo("id");
        }
        assertThat(badId.errorCode()).isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void unknownUsersAreNotFoundExactlyLikeHiddenOnes_D052() {
        TestUser viewer = createSignedInUser();

        GraphQlResponse unknownId = userById(viewer.accessToken(), UUID.randomUUID());
        GraphQlResponse unknownName = userByUsername(viewer.accessToken(), "nobody.here");
        GraphQlResponse longName = userByUsername(viewer.accessToken(), "x".repeat(500));

        for (GraphQlResponse response : new GraphQlResponse[] {unknownId, unknownName, longName}) {
            assertThat(response.errorCode()).isEqualTo("NOT_FOUND");
            assertThat(response.value("$.data.user")).isNull();
        }
    }

    @Test
    void aSuspendedUserIsNotFoundByIdAndByUsername_BR12_10() {
        TestUser viewer = createSignedInUser();
        TestUser target = createSignedInUser();
        rename(target, "suspended.one");
        assertThat(userById(viewer.accessToken(), target.id()).value("$.errors")).isNull();

        suspend(target);

        GraphQlResponse byId = userById(viewer.accessToken(), target.id());
        GraphQlResponse byName = userByUsername(viewer.accessToken(), "suspended.one");
        assertThat(byId.errorCode()).isEqualTo("NOT_FOUND");
        assertThat(byName.errorCode()).isEqualTo("NOT_FOUND");
        assertThat(byId.errorCode()).isEqualTo(userById(viewer.accessToken(), UUID.randomUUID()).errorCode());
    }

    @Test
    void theProvincesAreThe81OrderedByCode_BR8_1() {
        TestUser user = createSignedInUser();

        GraphQlResponse response = graphql("{ provinces { code name artworkKey } }", user.accessToken());

        List<Map<String, String>> provinces = response.path("$.data.provinces");
        assertThat(provinces).hasSize(81);
        assertThat(provinces.get(0)).isEqualTo(Map.of("code", "01", "name", "Adana", "artworkKey", "hometown-01"));
        assertThat(provinces.get(33)).isEqualTo(Map.of("code", "34", "name", "İstanbul", "artworkKey", "hometown-34"));
        assertThat(provinces.get(80)).isEqualTo(Map.of("code", "81", "name", "Düzce", "artworkKey", "hometown-81"));
        assertThat(provinces).extracting(p -> p.get("code")).isSorted();
    }

    @Test
    void everyProfileOperationNeedsASignedInUser_API3() {
        TestUser user = createSignedInUser();
        String id = user.id().toString();

        for (String document : new String[] {
            "{ user(id: \"" + id + "\") { id } }",
            "{ provinces { code } }",
            "{ notificationPreferences { type } }",
            "mutation { setProfilePrivacy(input: { isPrivate: true }) { user { id } } }",
            "mutation { setHometown(input: { provinceCode: \"06\" }) { user { id } } }",
            "mutation { setLanguage(input: { language: EN }) { user { id } } }",
            "mutation { updateProfile(input: { bio: \"x\" }) { user { id } } }",
            "mutation { setSocialLinks(input: { links: [] }) { user { id } } }",
            "mutation { sendFeedback(input: { text: \"x\", appVersion: \"1\" }) { success } }"}) {
            GraphQlResponse response = graphql(document);
            assertThat(response.errorCode()).as(document).isEqualTo("UNAUTHENTICATED");
        }
    }
}

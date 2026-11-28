package com.gezgin.profile;

import static org.assertj.core.api.Assertions.assertThat;

import com.gezgin.support.GraphQlResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** BR-12.6 to BR-12.8: content of a private account is hidden from other viewers, through the one policy. */
class ProfilePrivacyIT extends ProfileTestBase {

    private void givenLinks(TestUser owner) {
        setLinks(owner.accessToken(), List.of(link("INSTAGRAM", "https://instagram.com/owner")));
    }

    @Test
    void socialLinksAreVisibleToTheOwnerOfAPrivateAccount_BR12_7() {
        TestUser owner = createSignedInUser();
        givenLinks(owner);
        setPrivacy(owner.accessToken(), true);

        GraphQlResponse response = userById(owner.accessToken(), owner.id());

        assertThat(response.<List<?>>path("$.data.user.socialLinks")).hasSize(1);
        assertThat(response.<String>path("$.data.user.viewerRelationship")).isEqualTo("SELF");
        assertThat(response.<Boolean>path("$.data.user.isContentHidden")).isFalse();
        assertThat(response.<Boolean>path("$.data.user.isPrivate")).isTrue();
    }

    @Test
    void socialLinksAreHiddenFromAnotherViewerOfAPrivateAccountButTheBasicProfileIsNot_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        givenLinks(owner);
        updateProfile(owner.accessToken(), Map.of("bio", "About me", "firstName", "Owner"));
        setHometown(owner.accessToken(), "35");
        jdbc.update("UPDATE user_stats SET follower_count = 9, total_points = 120 WHERE user_id = ?", owner.id());
        setPrivacy(owner.accessToken(), true);

        GraphQlResponse response = userById(viewer.accessToken(), owner.id());

        assertThat(response.value("$.errors")).isNull();
        assertThat(response.<List<?>>path("$.data.user.socialLinks")).isEmpty();
        assertThat(response.<Boolean>path("$.data.user.isContentHidden")).isTrue();
        assertThat(response.<String>path("$.data.user.viewerRelationship")).isEqualTo("NONE");
        // The basic profile and the counts stay visible (BR-12.7 first row).
        assertThat(response.<Boolean>path("$.data.user.isPrivate")).isTrue();
        assertThat(response.<String>path("$.data.user.firstName")).isEqualTo("Owner");
        assertThat(response.<String>path("$.data.user.bio")).isEqualTo("About me");
        assertThat(response.<String>path("$.data.user.hometown.code")).isEqualTo("35");
        assertThat(response.<Integer>path("$.data.user.followersCount")).isEqualTo(9);
        assertThat(response.<Integer>path("$.data.user.totalPoints")).isEqualTo(120);
    }

    @Test
    void socialLinksOfAPublicAccountAreVisibleToEveryone_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        givenLinks(owner);

        GraphQlResponse response = userById(viewer.accessToken(), owner.id());

        assertThat(response.<List<?>>path("$.data.user.socialLinks")).hasSize(1);
        assertThat(response.<Boolean>path("$.data.user.isContentHidden")).isFalse();
    }

    @Test
    void goingPrivateAndPublicAgainChangesWhatAnotherViewerSeesAtOnce_BR12_6() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        givenLinks(owner);

        setPrivacy(owner.accessToken(), true);
        assertThat(userById(viewer.accessToken(), owner.id()).<List<?>>path("$.data.user.socialLinks")).isEmpty();
        setPrivacy(owner.accessToken(), false);
        assertThat(userById(viewer.accessToken(), owner.id()).<List<?>>path("$.data.user.socialLinks")).hasSize(1);
    }

    @Test
    void theSameRulesApplyWhenTheUserIsFoundByUsername_BR12_8() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        rename(owner, "private.owner");
        givenLinks(owner);
        setPrivacy(owner.accessToken(), true);

        GraphQlResponse response = userByUsername(viewer.accessToken(), "private.owner");

        assertThat(response.<List<?>>path("$.data.user.socialLinks")).isEmpty();
        assertThat(response.<Boolean>path("$.data.user.isContentHidden")).isTrue();
    }

    @Test
    void aSuspendedPrivateOwnerIsNotFoundNotHidden_BR12_10() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        setPrivacy(owner.accessToken(), true);
        suspend(owner);

        assertThat(userById(viewer.accessToken(), owner.id()).errorCode()).isEqualTo("NOT_FOUND");
    }

    @Test
    void theAvatarOfAPrivateAccountStaysVisibleBecauseItIsBasicProfile_BR12_7() {
        TestUser owner = createSignedInUser();
        TestUser viewer = createSignedInUser();
        updateProfile(owner.accessToken(), Map.of("avatarMediaId", uploadedMedia(owner).toString()));
        setPrivacy(owner.accessToken(), true);

        GraphQlResponse response = userById(viewer.accessToken(), owner.id());

        assertThat(response.<String>path("$.data.user.avatar.url")).isNotBlank();
        assertThat(download(viewer.accessToken(), response.path("$.data.user.avatar.url")).status()).isEqualTo(200);
    }
}
